package app.blik.feature.chats

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.blik.core.data.ChatEntity
import app.blik.core.data.MomentEntity
import app.blik.core.ui.R
import app.blik.core.ui.components.BlikAvatar
import app.blik.core.ui.components.BlikLogoMark
import app.blik.core.ui.components.BlikWordmark
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatsScreen(
    viewModel: ChatsViewModel,
    onOpenChat: (String) -> Unit,
    onPanicWiped: () -> Unit,
    onNewChat: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val archivedChats by viewModel.archivedChats.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val activeFilter by viewModel.chatFilter.collectAsStateWithLifecycle()
    val unreadChatsCount by viewModel.unreadChatsCount.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val moments by viewModel.moments.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val panicCountdown by viewModel.panicCountdown.collectAsStateWithLifecycle()

    var searchFocused by remember { mutableStateOf(false) }
    var activeMoment by remember { mutableStateOf<MomentEntity?>(null) }
    var showCreateMoment by remember { mutableStateOf(false) }
    var showNewChatSheet by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var contextMenuChatId by remember { mutableStateOf<String?>(null) }

    val searchHorizontalPad by animateDpAsState(
        targetValue = if (searchFocused) 8.dp else 16.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 400f),
        label = "searchExpand",
    )

    Box(modifier = modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = viewModel::pullToRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 108.dp),
            ) {
                // Header with Blik wordmark (Panic Triple-Tap) + Silent Hours Moon + Saved + New Chat
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val cm = remember(context) { androidx.credentials.CredentialManager.create(context) }
                        BlikWordmark(
                            onTripleTap = { viewModel.triggerPanicTripleTap(cm, onPanicWiped) },
                            modifier = Modifier.testTag("blik_wordmark_panic"),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (prefs.isInSilentHoursNow()) {
                                Surface(
                                    shape = RoundedCornerShape(BlikRadius.pill),
                                    color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                                    contentColor = BlikPalette.TurquoisePrimary,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.NightsStay,
                                            contentDescription = "Silent Hours active",
                                            tint = BlikPalette.TurquoisePrimary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("DND", style = MaterialTheme.typography.bodySmall, color = BlikPalette.TurquoisePrimary)
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        val savedId = viewModel.openSavedMessages()
                                        onOpenChat(savedId)
                                    }
                                },
                                modifier = Modifier.testTag("saved_messages_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = stringResource(R.string.chats_saved_messages),
                                    tint = BlikPalette.TurquoisePrimary,
                                )
                            }
                            IconButton(
                                onClick = { showNewChatSheet = true },
                                modifier = Modifier.testTag("new_chat_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddComment,
                                    contentDescription = stringResource(R.string.chats_new_chat),
                                    tint = BlikPalette.TurquoisePrimary,
                                )
                            }
                        }
                    }
                }

                // Sticky expanding search pill
                stickyHeader {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                            .padding(horizontal = searchHorizontalPad, vertical = 6.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = viewModel::onSearchChanged,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { searchFocused = it.isFocused }
                                .testTag("chats_search_input"),
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.onSearchChanged("") }) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Clear search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            },
                            placeholder = { Text(stringResource(R.string.chats_search_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(BlikRadius.pill),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedBorderColor = BlikPalette.TurquoisePrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                cursorColor = BlikPalette.TurquoisePrimary,
                            ),
                        )
                    }
                }

                // Chat folder filter pills
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val unreadLabel = if (unreadChatsCount > 0) {
                            "${context.getString(R.string.chats_filter_unread)} ($unreadChatsCount)"
                        } else {
                            context.getString(R.string.chats_filter_unread)
                        }
                        val filters = listOf(
                            ChatFilter.ALL to context.getString(R.string.chats_filter_all),
                            ChatFilter.UNREAD to unreadLabel,
                            ChatFilter.CHANNELS to context.getString(R.string.chats_filter_channels),
                        )
                        items(filters, key = { it.first.name }) { (filter, label) ->
                            val selected = activeFilter == filter
                            Surface(
                                modifier = Modifier
                                    .testTag("chat_filter_${filter.name.lowercase()}")
                                    .blikSpringClickable { viewModel.setChatFilter(filter) },
                                shape = RoundedCornerShape(BlikRadius.pill),
                                color = if (selected) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.surface,
                                contentColor = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }

                // Turquoise pull-to-refresh wave banner
                if (isRefreshing) {
                    item {
                        TurquoiseWaveBanner()
                    }
                }

                // B-Moments 24h ephemeral stories strip
                item {
                    BMomentsStrip(
                        moments = moments,
                        onAddMoment = { showCreateMoment = true },
                        onOpenMoment = { m ->
                            viewModel.markMomentViewed(m.id)
                            activeMoment = m
                        },
                    )
                }

                // Collapsible Archived Chats row
                if (archivedChats.isNotEmpty() && searchQuery.isBlank()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable { showArchived = !showArchived },
                            shape = RoundedCornerShape(BlikRadius.md),
                            color = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Archive, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.chats_archived_header, archivedChats.size),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = if (showArchived) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (showArchived) {
                        items(archivedChats, key = { "arch_${it.id}" }) { chat ->
                            Box(modifier = Modifier.animateItem()) {
                                ChatRowItem(
                                    chat = chat,
                                    onClick = { onOpenChat(chat.id) },
                                    onLongClick = { contextMenuChatId = chat.id },
                                )
                                ChatContextMenu(
                                    chat = chat,
                                    expanded = contextMenuChatId == chat.id,
                                    onDismiss = { contextMenuChatId = null },
                                    viewModel = viewModel,
                                )
                            }
                        }
                    }
                }

                if (chats.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp, horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BlikLogoMark(
                                size = 72.dp,
                                containerColor = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                                letterColor = BlikPalette.TurquoisePrimary,
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.chats_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = { showNewChatSheet = true },
                                shape = RoundedCornerShape(BlikRadius.md),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BlikPalette.TurquoisePrimary,
                                    contentColor = Color.Black,
                                ),
                            ) {
                                Text(stringResource(R.string.chats_new_chat))
                            }
                        }
                    }
                } else {
                    items(chats, key = { it.id }) { chat ->
                        Box(modifier = Modifier.animateItem()) {
                            ChatRowItem(
                                chat = chat,
                                onClick = { onOpenChat(chat.id) },
                                onLongClick = { contextMenuChatId = chat.id },
                            )
                            ChatContextMenu(
                                chat = chat,
                                expanded = contextMenuChatId == chat.id,
                                onDismiss = { contextMenuChatId = null },
                                viewModel = viewModel,
                            )
                        }
                    }
                }
            }
        }

        // Cancelable 3-second Panic Triple-Tap toast banner
        AnimatedVisibility(
            visible = panicCountdown != null,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(BlikRadius.lg),
                color = BlikPalette.DangerRed,
                contentColor = Color.White,
                shadowElevation = 12.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Panic Wipe in ${panicCountdown ?: 0}s...",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::cancelPanicCountdown) {
                        Text("CANCEL", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showNewChatSheet) {
        ModalBottomSheet(onDismissRequest = { showNewChatSheet = false }) {
            var contactQuery by remember { mutableStateOf("") }
            val filtered = remember(contacts, contactQuery) {
                if (contactQuery.isBlank()) contacts
                else contacts.filter {
                    it.nickname.contains(contactQuery, ignoreCase = true) ||
                        it.bID.contains(contactQuery, ignoreCase = true) ||
                        (it.phoneNumber?.contains(contactQuery, ignoreCase = true) == true)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.chats_new_chat), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = contactQuery,
                    onValueChange = { contactQuery = it },
                    placeholder = { Text(stringResource(R.string.people_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(BlikRadius.pill),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedBorderColor = BlikPalette.TurquoisePrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                if (filtered.isEmpty()) {
                    OutlinedButton(
                        onClick = {
                            showNewChatSheet = false
                            onNewChat()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(BlikRadius.md),
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.people_add_bid_title))
                    }
                    Spacer(Modifier.height(20.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier.height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it.id }) { contact ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            val chatId = viewModel.openOrCreateChat(contact)
                                            showNewChatSheet = false
                                            onOpenChat(chatId)
                                        }
                                    },
                                shape = RoundedCornerShape(BlikRadius.md),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BlikAvatar(
                                        name = contact.nickname,
                                        avatarUrl = contact.avatarUrl,
                                        size = 44.dp,
                                        isVerified = contact.isOnBlik,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = contact.nickname,
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        val handle = contact.bID.ifBlank { contact.phoneNumber.orEmpty() }
                                        if (handle.isNotBlank()) {
                                            Text(handle, style = MaterialTheme.typography.bodySmall, color = BlikPalette.TurquoisePrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    activeMoment?.let { moment ->
        MomentViewerDialog(
            moment = moment,
            onDismiss = { activeMoment = null },
        )
    }

    if (showCreateMoment) {
        CreateMomentDialog(
            onDismiss = { showCreateMoment = false },
            onCreate = { caption, mediaUri ->
                viewModel.addMoment(caption, mediaUri, context)
                showCreateMoment = false
            },
        )
    }
}

@Composable
private fun ChatContextMenu(
    chat: ChatEntity,
    expanded: Boolean,
    onDismiss: () -> Unit,
    viewModel: ChatsViewModel,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(
                        if (chat.isPinned) R.string.chats_action_unpin else R.string.chats_action_pin,
                    ),
                )
            },
            leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
            onClick = {
                viewModel.pinChat(chat.id, !chat.isPinned)
                onDismiss()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.chats_action_mute)) },
            leadingIcon = { Icon(Icons.Rounded.NotificationsOff, contentDescription = null) },
            onClick = {
                viewModel.muteChat(chat.id, !chat.isMuted)
                onDismiss()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.chats_action_mark_read)) },
            leadingIcon = { Icon(Icons.Rounded.MarkChatRead, contentDescription = null) },
            onClick = {
                viewModel.markRead(chat.id)
                onDismiss()
            },
        )
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(
                        if (chat.isArchived) R.string.chats_action_unarchive else R.string.chats_action_archive,
                    ),
                )
            },
            leadingIcon = {
                Icon(
                    if (chat.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                    contentDescription = null,
                )
            },
            onClick = {
                if (chat.isArchived) viewModel.unarchiveChat(chat.id)
                else viewModel.archiveChat(chat.id)
                onDismiss()
            },
        )
        if (!chat.isSystemChannel) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chats_action_delete), color = BlikPalette.DangerRed) },
                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = BlikPalette.DangerRed) },
                onClick = {
                    viewModel.deleteChat(chat.id)
                    onDismiss()
                },
            )
        }
    }
}

@Composable
private fun TurquoiseWaveBanner() {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "wavePhase",
    )
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp),
    ) {
        val path = Path()
        val midY = size.height / 2f
        path.moveTo(0f, midY)
        var x = 0f
        while (x <= size.width) {
            val y = midY + sin((x / size.width) * 4f * Math.PI + phase).toFloat() * 8f
            path.lineTo(x, y)
            x += 8f
        }
        drawPath(
            path = path,
            color = BlikPalette.TurquoisePrimary,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f),
        )
    }
}

@Composable
private fun BMomentsStrip(
    moments: List<MomentEntity>,
    onAddMoment: () -> Unit,
    onOpenMoment: (MomentEntity) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(66.dp)
                    .testTag("add_moment_button")
                    .blikSpringClickable(onClick = onAddMoment),
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(BlikPalette.TurquoisePrimary.copy(alpha = 0.14f))
                        .border(1.5.dp, BlikPalette.TurquoisePrimary, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add B-Moment", tint = BlikPalette.TurquoisePrimary)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "B-Moment",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                )
            }
        }
        items(moments, key = { it.id }) { m ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(66.dp)
                    .blikSpringClickable { onOpenMoment(m) },
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .border(
                            width = 2.dp,
                            color = if (m.viewed) MaterialTheme.colorScheme.outline else BlikPalette.TurquoisePrimary,
                            shape = RoundedCornerShape(18.dp),
                        )
                        .padding(3.dp),
                ) {
                    BlikAvatar(name = m.authorName, avatarUrl = m.mediaUri, size = 52.dp)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = m.authorName.substringBefore(" "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRowItem(
    chat: ChatEntity,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val timeLabel = remember(chat.lastMessageAtEpochMs) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(chat.lastMessageAtEpochMs))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_row_${chat.id}")
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BlikAvatar(
            name = chat.peerName,
            avatarUrl = chat.peerAvatarUrl,
            size = 54.dp,
            isSystemChannel = chat.isSystemChannel,
            isVerified = chat.isVerified,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = chat.peerName,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (chat.isMuted) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Rounded.NotificationsOff,
                            contentDescription = "Muted",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (chat.draftText.isNotBlank()) {
                    val draftPrefix = stringResource(R.string.chats_draft_prefix)
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = BlikPalette.TurquoisePrimary, fontWeight = FontWeight.SemiBold)) {
                                append("$draftPrefix ")
                            }
                            append(chat.draftText)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Text(
                        text = chat.lastMessagePreview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (chat.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    if (chat.unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(BlikPalette.TurquoisePrimary)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = chat.unreadCount.toString(),
                                color = Color.Black,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MomentViewerDialog(
    moment: MomentEntity,
    onDismiss: () -> Unit,
) {
    var progress by remember { mutableStateOf(0f) }
    LaunchedEffect(moment.id) {
        val steps = 50
        repeat(steps) {
            delay(100L)
            progress = (it + 1) / steps.toFloat()
        }
        onDismiss()
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF000000), Color(0xFF072B27), Color(0xFF000000)),
                    ),
                )
                .clickable(onClick = onDismiss),
        ) {
            if (!moment.mediaUri.isNullOrBlank()) {
                AsyncImage(
                    model = moment.mediaUri,
                    contentDescription = moment.caption,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.7f)),
                            ),
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = BlikPalette.TurquoisePrimary,
                    trackColor = Color.White.copy(alpha = 0.2f),
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BlikAvatar(name = moment.authorName, size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(moment.authorName, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                        Text("${moment.authorBid} • 24h E2EE B-Moment", color = BlikPalette.TurquoiseActive, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (moment.caption.isNotBlank()) {
                Text(
                    text = moment.caption,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier
                        .align(if (moment.mediaUri.isNullOrBlank()) Alignment.Center else Alignment.BottomCenter)
                        .padding(28.dp),
                )
            }
        }
    }
}

@Composable
private fun CreateMomentDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String?) -> Unit,
) {
    var caption by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New 24h B-Moment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(140) },
                    label = { Text("Encrypted story caption") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedBorderColor = BlikPalette.TurquoisePrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                )
                TextButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                ) {
                    Text(if (pickedUri != null) "Media attached ✓" else "Attach photo/video (optional)", color = BlikPalette.TurquoisePrimary)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = caption.isNotBlank() || pickedUri != null,
                onClick = { onCreate(caption, pickedUri) },
                colors = ButtonDefaults.buttonColors(containerColor = BlikPalette.TurquoisePrimary, contentColor = Color.Black),
            ) {
                Text("Post")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
