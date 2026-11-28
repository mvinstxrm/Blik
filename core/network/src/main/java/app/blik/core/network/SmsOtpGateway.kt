package app.blik.core.network

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.security.SecureRandom

data class SmsOtpEvent(
    val phone: String,
    val code: String?,
    val sender: String = "Blik ID",
    val viaRemoteServer: Boolean,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

object OtpAutofillBus {
    private val _codes = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val codes: SharedFlow<String> = _codes.asSharedFlow()

    fun emit(code: String) {
        val clean = code.filter(Char::isDigit).take(6)
        if (clean.length == 6) {
            _codes.tryEmit(clean)
        }
    }
}

object OtpGenerator {
    private val random = SecureRandom()

    fun generateSixDigits(): String {
        val number = 100_000 + random.nextInt(900_000)
        return number.toString()
    }
}
