package app.blik.feature.people

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.HowToReg
import app.blik.core.data.BlikBidUtils
import app.blik.core.data.FirestoreBidEntry
import app.blik.core.data.FirestoreCallSignal
import app.blik.core.data.FirestoreFriendRequest
import app.blik.core.data.BlikPreferencesStore
import app.blik.core.data.BlikUserPreferences
import app.blik.core.data.CallHistoryEntity
import app.blik.core.data.ChatRepository
import app.blik.core.data.ContactEntity
import app.blik.core.data.PeopleRepository
import app.blik.core.ui.R
import app.blik.core.ui.components.BlikAvatar
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PeopleSubTab {
    CONTACTS,
    CALLS,
}

sealed interface BidLookupState {
    data object Idle : BidLookupState
    data object Loading : BidLookupState
    data class Found(val entry: FirestoreBidEntry) : BidLookupState
    data object NotFound : BidLookupState
    data class Error(val message: String) : BidLookupState
}

data class StartedCallRef(
    val chatId: String,
    val callId: String,
    val peerName: String,
    val peerBid: String,
    val isVideo: Boolean,
)

class PeopleViewModel(
    private val peopleRepository: PeopleRepository,
    private val chatRepository: ChatRepository,
    private val prefsStore: BlikPreferencesStore,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _isSyncingContacts = MutableStateFlow(false)
    val isSyncingContacts: StateFlow<Boolean> = _isSyncingContacts.asStateFlow()

    private val _remoteBidLookup = MutableStateFlow<BidLookupState>(BidLookupState.Idle)
    val remoteBidLookup: StateFlow<BidLookupState> = _remoteBidLookup.asStateFlow()

    private val _dialogLookupState = MutableStateFlow<BidLookupState>(BidLookupState.Idle)
    val dialogLookupState: StateFlow<BidLookupState> = _dialogLookupState.asStateFlow()

    val friendRequests: StateFlow<List<FirestoreFriendRequest>> = peopleRepository.friendRequests
    val incomingCalls: StateFlow<List<FirestoreCallSignal>> = peopleRepository.incomingCalls

    val contacts: StateFlow<List<ContactEntity>> = combine(
        peopleRepository.observeContacts(),
        _query,
    ) { all, q ->
        if (q.isBlank()) all
        else all.filter {
            it.bID.contains(q, ignoreCase = true) ||
                it.nickname.contains(q, ignoreCase = true) ||
                (it.phoneNumber?.contains(q, ignoreCase = true) == true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val callHistory: StateFlow<List<CallHistoryEntity>> = combine(
        peopleRepository.observeCallHistory(),
        _query,
    ) { all, q ->
        if (q.isBlank()) all
        else all.filter {
            it.peerName.contains(q, ignoreCase = true) ||
                it.peerBid.contains(q, ignoreCase = true) ||
                (it.peerPhone?.contains(q, ignoreCase = true) == true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val prefs = prefsStore.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        BlikUserPreferences(),
    )

    private var searchJob: Job? = null
    private var dialogSearchJob: Job? = null

    fun onQueryChanged(value: String) {
        _query.value = value
        searchJob?.cancel()
        val handleOnly = BlikBidUtils.normalizeHandleOnly(value)
        if (!BlikBidUtils.isValidHandleOnly(handleOnly)) {
            _remoteBidLookup.value = BidLookupState.Idle
            return
        }
        _remoteBidLookup.value = BidLookupState.Loading
        searchJob = viewModelScope.launch {
            delay(350L)
            peopleRepository.lookupUserByBid(handleOnly)
                .onSuccess { entry ->
                    _remoteBidLookup.value = if (entry != null) BidLookupState.Found(entry) else BidLookupState.NotFound
                }
                .onFailure { err ->
                    _remoteBidLookup.value = BidLookupState.Error(err.localizedMessage ?: "Lookup failed")
                }
        }
    }

    fun lookupBidInDialog(rawQuery: String) {
        dialogSearchJob?.cancel()
        val handleOnly = BlikBidUtils.normalizeHandleOnly(rawQuery)
        if (!BlikBidUtils.isValidHandleOnly(handleOnly)) {
            _dialogLookupState.value = BidLookupState.Idle
            return
        }
        _dialogLookupState.value = BidLookupState.Loading
        dialogSearchJob = viewModelScope.launch {
            delay(250L)
            peopleRepository.lookupUserByBid(handleOnly)
                .onSuccess { entry ->
                    _dialogLookupState.value = if (entry != null) BidLookupState.Found(entry) else BidLookupState.NotFound
                }
                .onFailure { err ->
                    _dialogLookupState.value = BidLookupState.Error(err.localizedMessage ?: "Lookup failed")
                }
        }
    }

    fun resetDialogLookup() {
        dialogSearchJob?.cancel()
        _dialogLookupState.value = BidLookupState.Idle
    }

    fun sendFriendRequest(target: FirestoreBidEntry, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = peopleRepository.sendFriendRequest(target)
            onResult(res)
        }
    }

    fun respondToFriendRequest(
        request: FirestoreFriendRequest,
        accept: Boolean,
        onAcceptedChat: ((String) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            peopleRepository.respondToFriendRequest(request, accept)
                .onSuccess { chatId ->
                    if (accept && !chatId.isNullOrBlank()) {
                        onAcceptedChat?.invoke(chatId)
                    }
                }
        }
    }

    fun cancelOrRemoveFriend(requestId: String) {
        viewModelScope.launch {
            peopleRepository.cancelOrRemoveFriend(requestId)
        }
    }

    suspend fun messageFoundUser(entry: FirestoreBidEntry, nicknameOverride: String = ""): String {
        val contact = peopleRepository.saveFoundUserAsContact(entry, nicknameOverride)
        return chatRepository.openOrCreateChat(contact)
    }

    fun addOrRequestByScannedBid(
        rawHandle: String,
        onError: (String) -> Unit,
        onReadyChat: (String) -> Unit,
    ) {
        viewModelScope.launch {
            peopleRepository.addContactByBid(rawHandle, "")
                .onSuccess { contact ->
                    val chatId = chatRepository.openOrCreateChat(contact)
                    onReadyChat(chatId)
                }
                .onFailure { err ->
                    onError(err.localizedMessage ?: "User not found")
                }
        }
    }

    fun answerIncomingCall(signal: FirestoreCallSignal) {
        viewModelScope.launch {
            peopleRepository.updateCallSignalStatus(signal.id, "accepted", 0)
        }
    }

    fun declineIncomingCall(signal: FirestoreCallSignal) {
        viewModelScope.launch {
            peopleRepository.updateCallSignalStatus(signal.id, "declined", 0)
        }
    }

    fun syncDeviceContacts(context: Context, onComplete: ((Int) -> Unit)? = null) {
        if (_isSyncingContacts.value) return
        _isSyncingContacts.value = true
        viewModelScope.launch {
            val count = runCatching { peopleRepository.syncDeviceContacts(context) }.getOrDefault(0)
            _isSyncingContacts.value = false
            onComplete?.invoke(count)
        }
    }

    fun toggleAdded(contact: ContactEntity) {
        viewModelScope.launch {
            peopleRepository.toggleContactAdded(contact.id, !contact.isAdded)
        }
    }

    fun setNearbyOptIn(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setNearbyOptIn(enabled)
        }
    }

    suspend fun openChatWith(contact: ContactEntity): String {
        return chatRepository.openOrCreateChat(contact)
    }

    suspend fun startCallWithContact(contact: ContactEntity, isVideo: Boolean): StartedCallRef {
        val chatId = chatRepository.openOrCreateChat(contact)
        val handle = contact.bID.ifBlank { contact.phoneNumber ?: contact.id }
        val callId = peopleRepository.recordCall(
            peerId = contact.id,
            peerBid = handle,
            peerName = contact.nickname,
            peerPhone = contact.phoneNumber,
            peerAvatarUrl = contact.avatarUrl,
            isVideo = isVideo,
            direction = "outgoing",
        )
        return StartedCallRef(
            chatId = chatId,
            callId = callId,
            peerName = contact.nickname,
            peerBid = handle,
            isVideo = isVideo,
        )
    }

    suspend fun startCallFromHistory(item: CallHistoryEntity, isVideo: Boolean): StartedCallRef {
        val chatId = chatRepository.openOrCreateChatByPeer(
            peerName = item.peerName,
            peerBid = item.peerBid,
            peerId = item.peerId,
            avatarUrl = item.peerAvatarUrl,
        )
        val callId = peopleRepository.recordCall(
            peerId = item.peerId,
            peerBid = item.peerBid,
            peerName = item.peerName,
            peerPhone = item.peerPhone,
            peerAvatarUrl = item.peerAvatarUrl,
            isVideo = isVideo,
            direction = "outgoing",
        )
        return StartedCallRef(
            chatId = chatId,
            callId = callId,
            peerName = item.peerName,
            peerBid = item.peerBid,
            isVideo = isVideo,
        )
    }

    suspend fun openChatFromHistory(item: CallHistoryEntity): String {
        return chatRepository.openOrCreateChatByPeer(
            peerName = item.peerName,
            peerBid = item.peerBid,
            peerId = item.peerId,
            avatarUrl = item.peerAvatarUrl,
        )
    }

    fun recordCallFromChat(
        chatId: String,
        peerName: String,
        peerBid: String,
        isVideo: Boolean,
        onReady: (callId: String) -> Unit,
    ) {
        viewModelScope.launch {
            val callId = peopleRepository.recordCall(
                peerId = peerBid.ifBlank { chatId },
                peerBid = peerBid,
                peerName = peerName,
                peerPhone = null,
                peerAvatarUrl = null,
                isVideo = isVideo,
                direction = "outgoing",
            )
            onReady(callId)
        }
    }

    fun updateCallOutcome(callId: String, missed: Boolean, durationSec: Int) {
        if (callId.isBlank()) return
        viewModelScope.launch {
            peopleRepository.updateCallOutcome(
                callId = callId,
                direction = if (missed) "missed" else "outgoing",
                durationSec = durationSec,
            )
        }
    }

    fun deleteCallHistory(callId: String) {
        viewModelScope.launch { peopleRepository.deleteCallHistory(callId) }
    }

    fun clearCallHistory() {
        viewModelScope.launch { peopleRepository.clearCallHistory() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(
    viewModel: PeopleViewModel,
    onOpenChat: (String) -> Unit,
    onStartCall: (peerName: String, peerBid: String, isVideo: Boolean, chatId: String, callId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val callHistory by viewModel.callHistory.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncingContacts.collectAsStateWithLifecycle()
    val friendRequests by viewModel.friendRequests.collectAsStateWithLifecycle()
    val remoteLookup by viewModel.remoteBidLookup.collectAsStateWithLifecycle()
    val dialogLookup by viewModel.dialogLookupState.collectAsStateWithLifecycle()

    var subTab by remember { mutableStateOf(PeopleSubTab.CONTACTS) }
    var previewContact by remember { mutableStateOf<ContactEntity?>(null) }
    var showAddBidDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }

    val pendingRequests = remember(friendRequests, prefs.userId) {
        friendRequests.filter { it.status == "pending" }
    }

    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasContactsPermission = granted
        if (granted) {
            viewModel.syncDeviceContacts(context) { count ->
                Toast.makeText(context, "Synced $count contacts", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val ok = grants.values.any { it }
        viewModel.setNearbyOptIn(ok)
    }

    // Automatically sync device contacts whenever permission is present
    LaunchedEffect(hasContactsPermission) {
        if (hasContactsPermission) {
            viewModel.syncDeviceContacts(context)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.nav_people),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (hasContactsPermission) {
                                viewModel.syncDeviceContacts(context) { count ->
                                    Toast.makeText(context, "Synced $count contacts", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            }
                        },
                        modifier = Modifier.testTag("sync_contacts_icon_button"),
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = BlikPalette.TurquoisePrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Sync device contacts",
                                tint = BlikPalette.TurquoisePrimary,
                            )
                        }
                    }
                    IconButton(
                        onClick = { showQrScanner = true },
                        modifier = Modifier.testTag("scan_qr_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = stringResource(R.string.people_scan_qr),
                            tint = BlikPalette.TurquoisePrimary,
                        )
                    }
                    IconButton(
                        onClick = { showAddBidDialog = true },
                        modifier = Modifier.testTag("add_by_bid_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = "Add by bID",
                            tint = BlikPalette.TurquoisePrimary,
                        )
                    }
                }
            }
        }

        // Contacts / Calls Sub-tabs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SubTabPill(
                    label = stringResource(R.string.people_tab_contacts),
                    icon = Icons.Rounded.Contacts,
                    selected = subTab == PeopleSubTab.CONTACTS,
                    count = contacts.size,
                    onClick = { subTab = PeopleSubTab.CONTACTS },
                    modifier = Modifier.weight(1f).testTag("people_subtab_contacts"),
                )
                SubTabPill(
                    label = stringResource(R.string.people_tab_calls),
                    icon = Icons.Rounded.Call,
                    selected = subTab == PeopleSubTab.CALLS,
                    count = callHistory.size,
                    onClick = { subTab = PeopleSubTab.CALLS },
                    modifier = Modifier.weight(1f).testTag("people_subtab_calls"),
                )
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("people_search_input"),
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChanged("") }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                placeholder = { Text(stringResource(R.string.people_search_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(BlikRadius.pill),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    focusedBorderColor = BlikPalette.TurquoisePrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    cursorColor = BlikPalette.TurquoisePrimary,
                ),
            )
        }

        if (prefs.userBid.isNotBlank()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("people_my_bid_banner")
                        .blikSpringClickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("bID", prefs.userBid))
                            Toast.makeText(context, context.getString(R.string.profile_copied), Toast.LENGTH_SHORT).show()
                        },
                    shape = RoundedCornerShape(BlikRadius.md),
                    color = BlikPalette.TurquoisePrimary.copy(alpha = 0.12f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.people_your_bid_label, prefs.userBid),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = BlikPalette.TurquoisePrimary,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.profile_copied),
                            tint = BlikPalette.TurquoisePrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        if (subTab == PeopleSubTab.CONTACTS) {
            when (val lookup = remoteLookup) {
                is BidLookupState.Loading -> {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(BlikRadius.md),
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = BlikPalette.TurquoisePrimary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text("Searching Blik directory…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                is BidLookupState.Found -> {
                    if (lookup.entry.userId != prefs.userId) {
                        item {
                            RemoteBidSearchResultCard(
                                entry = lookup.entry,
                                onSendRequest = {
                                    viewModel.sendFriendRequest(lookup.entry) { res ->
                                        res.onSuccess { status ->
                                            val msg = when (status) {
                                                "already_friends" -> context.getString(R.string.people_request_accepted)
                                                else -> context.getString(R.string.people_request_sent)
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onMessage = {
                                    scope.launch {
                                        val chatId = viewModel.messageFoundUser(lookup.entry)
                                        onOpenChat(chatId)
                                    }
                                },
                            )
                        }
                    }
                }
                is BidLookupState.NotFound -> {
                    item {
                        Text(
                            text = stringResource(R.string.people_user_not_found),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                else -> Unit
            }

            if (pendingRequests.isNotEmpty() && query.isBlank()) {
                item {
                    Text(
                        text = "${stringResource(R.string.people_friend_requests)} (${pendingRequests.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                items(pendingRequests, key = { "req_${it.id}" }) { req ->
                    val isIncoming = req.toUid == prefs.userId
                    FriendRequestRowCard(
                        request = req,
                        isIncoming = isIncoming,
                        onAccept = {
                            viewModel.respondToFriendRequest(req, accept = true) { chatId ->
                                Toast.makeText(context, context.getString(R.string.people_request_accepted), Toast.LENGTH_SHORT).show()
                                onOpenChat(chatId)
                            }
                        },
                        onDeclineOrCancel = {
                            if (isIncoming) {
                                viewModel.respondToFriendRequest(req, accept = false)
                            } else {
                                viewModel.cancelOrRemoveFriend(req.id)
                            }
                        },
                    )
                }
            }

            // Permission prompt card if READ_CONTACTS is not granted yet
            if (!hasContactsPermission) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("connect_contacts_card"),
                        shape = RoundedCornerShape(BlikRadius.lg),
                        color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, BlikPalette.TurquoisePrimary.copy(alpha = 0.4f)),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Contacts,
                                    contentDescription = null,
                                    tint = BlikPalette.TurquoisePrimary,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.people_sync_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.people_sync_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("connect_contacts_button"),
                                shape = RoundedCornerShape(BlikRadius.md),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BlikPalette.TurquoisePrimary,
                                    contentColor = Color.Black,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.people_sync_button),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }

            // Invite Friends card
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invite_friends_card")
                        .blikSpringClickable {
                            val bId = prefs.userBid.ifBlank { "bID_blik" }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Join me on Blik — Signal-grade E2EE messenger: https://blik.app/u/$bId",
                                )
                            }
                            context.startActivity(Intent.createChooser(intent, "Invite to Blik"))
                        },
                    shape = RoundedCornerShape(BlikRadius.lg),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(BlikRadius.sm))
                                .background(BlikPalette.TurquoisePrimary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Invite",
                                tint = BlikPalette.TurquoisePrimary,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.people_invite_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.people_invite_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Nearby Blik opt-in BLE discovery
            item {
                NearbyBlikCard(
                    enabled = prefs.nearbyBlikOptIn,
                    onToggle = { turnOn ->
                        if (!turnOn) {
                            viewModel.setNearbyOptIn(false)
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            blePermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.BLUETOOTH_SCAN,
                                    Manifest.permission.BLUETOOTH_ADVERTISE,
                                    Manifest.permission.BLUETOOTH_CONNECT,
                                ),
                            )
                        } else {
                            viewModel.setNearbyOptIn(true)
                        }
                    },
                )
            }

            // Quick strip of favorites / Blik contacts
            if (contacts.isNotEmpty() && query.isBlank()) {
                item {
                    Text(
                        text = stringResource(R.string.people_recent),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(contacts.take(10), key = { "recent_${it.id}" }) { contact ->
                            Column(
                                modifier = Modifier
                                    .width(76.dp)
                                    .blikSpringClickable { previewContact = contact },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                BlikAvatar(
                                    name = contact.nickname,
                                    avatarUrl = contact.avatarUrl,
                                    size = 58.dp,
                                    isOnline = contact.isOnline,
                                    isVerified = contact.isOnBlik,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = contact.nickname.substringBefore(" "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            if (contacts.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(BlikRadius.lg),
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.people_empty_contacts),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(14.dp))
                            OutlinedButton(
                                onClick = { showAddBidDialog = true },
                                shape = RoundedCornerShape(BlikRadius.md),
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.people_add_bid_title))
                            }
                        }
                    }
                }
            } else {
                items(contacts, key = { it.id }) { contact ->
                    ContactRowCard(
                        contact = contact,
                        modifier = Modifier.animateItem(),
                        onClick = { previewContact = contact },
                        onChat = {
                            scope.launch {
                                val chatId = viewModel.openChatWith(contact)
                                onOpenChat(chatId)
                            }
                        },
                        onVoiceCall = {
                            scope.launch {
                                val ref = viewModel.startCallWithContact(contact, isVideo = false)
                                onStartCall(ref.peerName, ref.peerBid, false, ref.chatId, ref.callId)
                            }
                        },
                        onVideoCall = {
                            scope.launch {
                                val ref = viewModel.startCallWithContact(contact, isVideo = true)
                                onStartCall(ref.peerName, ref.peerBid, true, ref.chatId, ref.callId)
                            }
                        },
                    )
                }
            }
        } else {
            // CALLS SUB-TAB
            if (callHistory.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(BlikRadius.lg),
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = null,
                                tint = BlikPalette.TurquoisePrimary,
                                modifier = Modifier.size(36.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.people_empty_calls),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = { subTab = PeopleSubTab.CONTACTS },
                                shape = RoundedCornerShape(BlikRadius.md),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BlikPalette.TurquoisePrimary,
                                    contentColor = Color.Black,
                                ),
                            ) {
                                Text(stringResource(R.string.people_tab_contacts))
                            }
                        }
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { viewModel.clearCallHistory() }) {
                            Text("Clear all", color = BlikPalette.DangerRed)
                        }
                    }
                }
                items(callHistory, key = { it.id }) { call ->
                    CallHistoryRowCard(
                        call = call,
                        modifier = Modifier.animateItem(),
                        onOpenChat = {
                            scope.launch {
                                val chatId = viewModel.openChatFromHistory(call)
                                onOpenChat(chatId)
                            }
                        },
                        onVoiceCall = {
                            scope.launch {
                                val ref = viewModel.startCallFromHistory(call, isVideo = false)
                                onStartCall(ref.peerName, ref.peerBid, false, ref.chatId, ref.callId)
                            }
                        },
                        onVideoCall = {
                            scope.launch {
                                val ref = viewModel.startCallFromHistory(call, isVideo = true)
                                onStartCall(ref.peerName, ref.peerBid, true, ref.chatId, ref.callId)
                            }
                        },
                        onDelete = { viewModel.deleteCallHistory(call.id) },
                    )
                }
            }
        }
    }

    previewContact?.let { selected ->
        ModalBottomSheet(onDismissRequest = { previewContact = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BlikAvatar(
                    name = selected.nickname,
                    avatarUrl = selected.avatarUrl,
                    size = 84.dp,
                    isOnline = selected.isOnline,
                    isVerified = selected.isOnBlik,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    selected.nickname,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                val subtitle = buildList {
                    if (selected.bID.isNotBlank()) add(selected.bID)
                    if (!selected.phoneNumber.isNullOrBlank()) add(selected.phoneNumber)
                }.joinToString(" • ")
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = BlikPalette.TurquoisePrimary,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (selected.isOnBlik) "E2EE Key: ${selected.identityKey}" else "Phone contact • Ready for Blik invite or call",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))

                // Primary Action Row: Message + Voice Call + Video Call
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                val chatId = viewModel.openChatWith(selected)
                                previewContact = null
                                onOpenChat(chatId)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("message_contact_button"),
                        shape = RoundedCornerShape(BlikRadius.md),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BlikPalette.TurquoisePrimary,
                            contentColor = Color.Black,
                        ),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.people_message))
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val ref = viewModel.startCallWithContact(selected, isVideo = false)
                                previewContact = null
                                onStartCall(ref.peerName, ref.peerBid, false, ref.chatId, ref.callId)
                            }
                        },
                        modifier = Modifier.height(48.dp).testTag("contact_voice_call_button"),
                        shape = RoundedCornerShape(BlikRadius.md),
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "Voice Call", tint = BlikPalette.TurquoisePrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val ref = viewModel.startCallWithContact(selected, isVideo = true)
                                previewContact = null
                                onStartCall(ref.peerName, ref.peerBid, true, ref.chatId, ref.callId)
                            }
                        },
                        modifier = Modifier.height(48.dp).testTag("contact_video_call_button"),
                        shape = RoundedCornerShape(BlikRadius.md),
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "Video Call", tint = BlikPalette.TurquoisePrimary)
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!selected.phoneNumber.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${selected.phoneNumber}"))
                                runCatching { context.startActivity(dialIntent) }
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(BlikRadius.md),
                        ) {
                            Icon(Icons.Rounded.Dialpad, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dial")
                        }
                    }
                    if (!selected.isOnBlik) {
                        OutlinedButton(
                            onClick = {
                                val myBid = prefs.userBid.ifBlank { "bID_blik" }
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Join me on Blik: https://blik.app/u/$myBid",
                                    )
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Invite ${selected.nickname}"))
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(BlikRadius.md),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Invite")
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showAddBidDialog) {
        AddContactByBidDialog(
            myUid = prefs.userId,
            lookupState = dialogLookup,
            onQueryBid = viewModel::lookupBidInDialog,
            onDismiss = {
                viewModel.resetDialogLookup()
                showAddBidDialog = false
            },
            onSendFriendRequest = { found ->
                viewModel.sendFriendRequest(found) { res ->
                    res.onSuccess {
                        Toast.makeText(context, context.getString(R.string.people_request_sent), Toast.LENGTH_SHORT).show()
                        viewModel.resetDialogLookup()
                        showAddBidDialog = false
                    }.onFailure { err ->
                        Toast.makeText(context, err.localizedMessage ?: "Failed", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onMessageFound = { found, nicknameOverride ->
                scope.launch {
                    val chatId = viewModel.messageFoundUser(found, nicknameOverride)
                    viewModel.resetDialogLookup()
                    showAddBidDialog = false
                    onOpenChat(chatId)
                }
            },
        )
    }

    if (showQrScanner) {
        QrScannerSheet(
            onScannedBid = { scannedBid ->
                showQrScanner = false
                viewModel.addOrRequestByScannedBid(
                    rawHandle = scannedBid,
                    onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
                    onReadyChat = { chatId -> onOpenChat(chatId) },
                )
            },
            onDismiss = { showQrScanner = false },
        )
    }
}

@Composable
private fun SubTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(BlikRadius.pill))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(BlikRadius.pill),
        color = if (selected) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (count > 0) "$label ($count)" else label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ContactRowCard(
    contact: ContactEntity,
    onClick: () -> Unit,
    onChat: () -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("contact_card_${contact.id}")
            .blikSpringClickable(onClick = onClick),
        shape = RoundedCornerShape(BlikRadius.md),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BlikAvatar(
                name = contact.nickname,
                avatarUrl = contact.avatarUrl,
                size = 48.dp,
                isOnline = contact.isOnline,
                isVerified = contact.isOnBlik,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.nickname,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = when {
                    contact.bID.isNotBlank() && !contact.phoneNumber.isNullOrBlank() -> "${contact.bID} • ${contact.phoneNumber}"
                    contact.bID.isNotBlank() -> contact.bID
                    !contact.phoneNumber.isNullOrBlank() -> contact.phoneNumber
                    else -> ""
                }
                if (!sub.isNullOrBlank()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (contact.bID.isNotBlank()) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onChat,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Chat with ${contact.nickname}",
                    tint = BlikPalette.TurquoisePrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onVoiceCall,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Voice call ${contact.nickname}",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onVideoCall,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = "Video call ${contact.nickname}",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun CallHistoryRowCard(
    call: CallHistoryEntity,
    onOpenChat: () -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeLabel = remember(call.createdAtEpochMs) {
        SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(call.createdAtEpochMs))
    }
    val dirIcon = when (call.direction) {
        "missed" -> Icons.AutoMirrored.Rounded.CallMissed
        "incoming" -> Icons.AutoMirrored.Rounded.CallReceived
        else -> Icons.AutoMirrored.Rounded.CallMade
    }
    val dirColor = if (call.direction == "missed") BlikPalette.DangerRed else BlikPalette.TurquoisePrimary

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .blikSpringClickable(onClick = onOpenChat),
        shape = RoundedCornerShape(BlikRadius.md),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BlikAvatar(
                name = call.peerName,
                avatarUrl = call.peerAvatarUrl,
                size = 46.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = call.peerName,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = dirIcon,
                        contentDescription = call.direction,
                        tint = dirColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    val durText = if (call.durationSec > 0) " • ${call.durationSec}s" else ""
                    Text(
                        text = "$timeLabel$durText",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (call.direction == "missed") BlikPalette.DangerRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = onVoiceCall,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Voice Call",
                    tint = BlikPalette.TurquoisePrimary,
                )
            }
            IconButton(
                onClick = onVideoCall,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = "Video Call",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun RemoteBidSearchResultCard(
    entry: FirestoreBidEntry,
    onSendRequest: () -> Unit,
    onMessage: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("remote_bid_result_card"),
        shape = RoundedCornerShape(BlikRadius.lg),
        color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, BlikPalette.TurquoisePrimary.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BlikAvatar(
                    name = entry.nickname,
                    avatarUrl = entry.avatarUrl,
                    size = 46.dp,
                    isOnline = entry.online,
                    isVerified = true,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.nickname,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = entry.bID,
                        style = MaterialTheme.typography.bodySmall,
                        color = BlikPalette.TurquoisePrimary,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onSendRequest,
                    modifier = Modifier.weight(1f).height(44.dp).testTag("send_friend_request_btn"),
                    shape = RoundedCornerShape(BlikRadius.md),
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.people_send_request), maxLines = 1)
                }
                Button(
                    onClick = onMessage,
                    modifier = Modifier.weight(1f).height(44.dp).testTag("message_found_user_btn"),
                    shape = RoundedCornerShape(BlikRadius.md),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlikPalette.TurquoisePrimary,
                        contentColor = Color.Black,
                    ),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.people_message), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun FriendRequestRowCard(
    request: FirestoreFriendRequest,
    isIncoming: Boolean,
    onAccept: () -> Unit,
    onDeclineOrCancel: () -> Unit,
) {
    val peerName = if (isIncoming) request.fromNickname else request.toNickname
    val peerBid = if (isIncoming) request.fromBid else request.toBid

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("friend_request_card_${request.id}"),
        shape = RoundedCornerShape(BlikRadius.md),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            1.dp,
            if (isIncoming) BlikPalette.TurquoisePrimary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BlikAvatar(name = peerName, avatarUrl = null, size = 44.dp, isVerified = true)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = peerName,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$peerBid • " + if (isIncoming) {
                            stringResource(R.string.people_incoming_request)
                        } else {
                            stringResource(R.string.people_outgoing_request)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isIncoming) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isIncoming) {
                    Button(
                        onClick = onAccept,
                        modifier = Modifier.weight(1f).height(42.dp).testTag("accept_friend_request_btn"),
                        shape = RoundedCornerShape(BlikRadius.md),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BlikPalette.TurquoisePrimary,
                            contentColor = Color.Black,
                        ),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.people_accept))
                    }
                    OutlinedButton(
                        onClick = onDeclineOrCancel,
                        modifier = Modifier.weight(1f).height(42.dp).testTag("decline_friend_request_btn"),
                        shape = RoundedCornerShape(BlikRadius.md),
                    ) {
                        Text(stringResource(R.string.people_decline), color = BlikPalette.DangerRed)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDeclineOrCancel,
                        modifier = Modifier.fillMaxWidth().height(42.dp).testTag("cancel_friend_request_btn"),
                        shape = RoundedCornerShape(BlikRadius.md),
                    ) {
                        Text(stringResource(R.string.people_cancel_request))
                    }
                }
            }
        }
    }
}

@Composable
private fun AddContactByBidDialog(
    myUid: String,
    lookupState: BidLookupState,
    onQueryBid: (String) -> Unit,
    onDismiss: () -> Unit,
    onSendFriendRequest: (FirestoreBidEntry) -> Unit,
    onMessageFound: (FirestoreBidEntry, nicknameOverride: String) -> Unit,
) {
    var handle by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }

    val foundEntry = (lookupState as? BidLookupState.Found)?.entry?.takeIf { it.userId != myUid }
    val isSelf = (lookupState as? BidLookupState.Found)?.entry?.userId == myUid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.people_add_bid_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedBorderColor = BlikPalette.TurquoisePrimary,
                    focusedLabelColor = BlikPalette.TurquoisePrimary,
                    cursorColor = BlikPalette.TurquoisePrimary,
                )
                OutlinedTextField(
                    value = handle,
                    onValueChange = {
                        handle = it
                        onQueryBid(it)
                    },
                    label = { Text("bID (e.g. bID_alex)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("add_bid_input"),
                )

                when (lookupState) {
                    is BidLookupState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = BlikPalette.TurquoisePrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Searching...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    is BidLookupState.NotFound -> {
                        Text(
                            text = stringResource(R.string.people_user_not_found),
                            style = MaterialTheme.typography.bodySmall,
                            color = BlikPalette.DangerRed,
                        )
                    }
                    is BidLookupState.Error -> {
                        Text(
                            text = lookupState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = BlikPalette.DangerRed,
                        )
                    }
                    is BidLookupState.Found -> {
                        if (isSelf) {
                            Text(
                                text = "That's your own bID",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (foundEntry != null) {
                            Surface(
                                shape = RoundedCornerShape(BlikRadius.md),
                                color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BlikAvatar(name = foundEntry.nickname, avatarUrl = foundEntry.avatarUrl, size = 38.dp, isVerified = true)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(foundEntry.nickname, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                        Text(foundEntry.bID, style = MaterialTheme.typography.bodySmall, color = BlikPalette.TurquoisePrimary)
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = nickname,
                                onValueChange = { nickname = it },
                                label = { Text("Custom name (optional)") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    BidLookupState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = foundEntry != null,
                    onClick = { foundEntry?.let(onSendFriendRequest) },
                ) {
                    Text(stringResource(R.string.people_send_request))
                }
                Button(
                    enabled = foundEntry != null,
                    onClick = { foundEntry?.let { onMessageFound(it, nickname) } },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlikPalette.TurquoisePrimary,
                        contentColor = Color.Black,
                    ),
                ) {
                    Text(stringResource(R.string.people_message))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun NearbyBlikCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "nearby")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "alpha",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BlikRadius.md),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (enabled) BlikPalette.TurquoisePrimary.copy(alpha = 0.2f * alpha)
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BluetoothSearching,
                    contentDescription = "Nearby Blik",
                    tint = if (enabled) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Nearby Blik",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (enabled) "Broadcasting encrypted bID via BLE" else "Opt-in BLE discovery (off by default)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = BlikPalette.TurquoisePrimary,
                ),
            )
        }
    }
}
