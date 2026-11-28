package app.blik.core.network

import app.blik.core.crypto.SecureTokenStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.CertificatePinner
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import kotlin.math.min

enum class WsConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    STANDALONE_LOCAL,
}

class BlikWebSocketClient(
    private val okHttpClient: OkHttpClient,
    private val wsUrl: String,
    private val tokenStore: SecureTokenStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val _events = MutableSharedFlow<WsEventDto>(extraBufferCapacity = 64)
    val events: SharedFlow<WsEventDto> = _events.asSharedFlow()

    private val _state = MutableStateFlow(WsConnectionState.STANDALONE_LOCAL)
    val state: StateFlow<WsConnectionState> = _state.asStateFlow()

    private var socket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectAttempt = 0
    private var shouldRun = false

    fun connect() {
        shouldRun = true
        val token = tokenStore.getString("access_jwt")
        if (token.isNullOrBlank()) {
            _state.value = WsConnectionState.STANDALONE_LOCAL
            return
        }
        openSocket(token)
    }

    private fun openSocket(token: String) {
        _state.value = WsConnectionState.CONNECTING
        val request = Request.Builder()
            .url(wsUrl)
            .addHeader("Authorization", "Bearer $token")
            .build()
        socket?.cancel()
        socket = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    reconnectAttempt = 0
                    _state.value = WsConnectionState.CONNECTED
                    startHeartbeat(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    runCatching {
                        json.decodeFromString<WsEventDto>(text)
                    }.getOrNull()?.let { event ->
                        _events.tryEmit(event)
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    heartbeatJob?.cancel()
                    _state.value = WsConnectionState.STANDALONE_LOCAL
                    scheduleReconnect()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    heartbeatJob?.cancel()
                    _state.value = WsConnectionState.DISCONNECTED
                    if (shouldRun) scheduleReconnect()
                }
            },
        )
    }

    private fun startHeartbeat(webSocket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(30_000L)
                webSocket.send("""{"type":"ping"}""")
            }
        }
    }

    private fun scheduleReconnect() {
        if (!shouldRun) return
        val delayMs = min(30_000L, 1_000L * (1 shl min(reconnectAttempt, 5)))
        reconnectAttempt++
        scope.launch {
            delay(delayMs)
            val token = tokenStore.getString("access_jwt") ?: return@launch
            if (shouldRun) openSocket(token)
        }
    }

    fun sendEvent(event: WsEventDto): Boolean {
        val ws = socket ?: return false
        return ws.send(json.encodeToString(event))
    }

    fun disconnect() {
        shouldRun = false
        heartbeatJob?.cancel()
        socket?.close(1000, "User disconnect")
        socket = null
        _state.value = WsConnectionState.DISCONNECTED
    }
}

object BlikNetworkFactory {
    fun createOkHttpClient(tokenStore: SecureTokenStore, enablePinning: Boolean = true): OkHttpClient {
        val authInterceptor = Interceptor { chain ->
            val original = chain.request()
            val token = tokenStore.getString("access_jwt")
            val request = if (!token.isNullOrBlank() && !original.url.encodedPath.contains("/auth/")) {
                original.newBuilder()
                    .addHeader("Authorization", "Bearer $token")
                    .build()
            } else {
                original
            }
            chain.proceed(request)
        }

        val builder = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .addInterceptor(authInterceptor)

        if (enablePinning) {
            // Certificate pinning to production api.blik.app host (disabled for localhost/10.0.2.2)
            val pinner = CertificatePinner.Builder()
                .add("api.blik.app", "sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
                .add("api.blik.app", "sha256/BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=")
                .build()
            builder.certificatePinner(pinner)
        }

        return builder.build()
    }

    fun createApiService(baseUrl: String, client: OkHttpClient): BlikApiService {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(BlikApiService::class.java)
    }
}
