package app.blik.feature.people

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.blik.core.data.BlikPreferencesStore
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

class PeopleViewModel(
    private val peopleRepository: PeopleRepository,
    private val chatRepository: ChatRepository,
    private val prefsStore: BlikPreferencesStore,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val contacts: StateFlow<List<ContactEntity>> = combine(
        peopleRepository.observeContacts(),
        _query,
    ) { all, q ->
        if (q.isBlank()) all
        else all.filter {
            it.bID.contains(q, ignoreCase = true) || it.nickname.contains(q, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val prefs = prefsStore.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        app.blik.core.data.BlikUserPreferences(),
    )

    private var searchJob: Job? = null

    fun onQueryChanged(value: String) {
        _query.value = value
        searchJob?.cancel()
        if (value.trim().length >= 2) {
            searchJob = viewModelScope.launch {
                delay(350L)
                peopleRepository.searchRemoteAndSync(value.trim())
            }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(
    viewModel: PeopleViewModel,
    onOpenChat: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    var previewContact by remember { mutableStateOf<ContactEntity?>(null) }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val ok = grants.values.any { it }
        viewModel.setNearbyOptIn(ok)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_people),
                style = MaterialTheme.typography.displayLarge,
            )
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("people_search_input"),
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text(stringResource(R.string.people_search_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(BlikRadius.pill),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BlikPalette.TurquoisePrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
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
                color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    BlikPalette.TurquoisePrimary.copy(alpha = 0.35f),
                ),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(BlikRadius.sm))
                            .background(BlikPalette.TurquoisePrimary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Invite",
                            tint = Color.Black,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.people_invite_title),
                            style = MaterialTheme.typography.titleMedium,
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

        // Recent contacts grid strip
        if (contacts.isNotEmpty() && query.isBlank()) {
            item {
                Text(
                    text = stringResource(R.string.people_recent),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(contacts.take(6), key = { "recent_${it.id}" }) { contact ->
                        Column(
                            modifier = Modifier
                                .width(76.dp)
                                .blikSpringClickable { previewContact = contact },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BlikAvatar(
                                name = contact.nickname,
                                avatarUrl = contact.avatarUrl,
                                size = 60.dp,
                                isOnline = contact.isOnline,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = contact.nickname.substringBefore(" "),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Search / Directory Results
        itemsIndexed(contacts, key = { _, c -> c.id }) { index, contact ->
            var visible by remember { mutableStateOf(false) }
            LaunchedEffect(contact.id) {
                delay((index * 35L).coerceAtMost(210L))
                visible = true
            }
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(220)) + slideInVertically { it / 4 },
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_card_${contact.bID}")
                        .blikSpringClickable { previewContact = contact },
                    shape = RoundedCornerShape(BlikRadius.md),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BlikAvatar(
                            name = contact.nickname,
                            avatarUrl = contact.avatarUrl,
                            size = 48.dp,
                            isOnline = contact.isOnline,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = contact.nickname,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = contact.bID,
                                style = MaterialTheme.typography.bodySmall,
                                color = BlikPalette.TurquoisePrimary,
                            )
                        }
                        if (contact.isAdded) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = "In contacts",
                                tint = BlikPalette.TurquoisePrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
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
                )
                Spacer(Modifier.height(14.dp))
                Text(selected.nickname, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    selected.bID,
                    style = MaterialTheme.typography.bodyLarge,
                    color = BlikPalette.TurquoisePrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "E2EE Key: ${selected.identityKey}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = { viewModel.toggleAdded(selected) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("add_contact_button"),
                        shape = RoundedCornerShape(BlikRadius.md),
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (selected.isAdded) "Added" else stringResource(R.string.people_add_contact))
                    }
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
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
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
                Text("Nearby Blik", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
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
