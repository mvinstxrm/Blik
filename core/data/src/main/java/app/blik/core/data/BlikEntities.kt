package app.blik.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val id: String,
    val peerId: String,
    val peerBid: String,
    val peerName: String,
    val peerAvatarUrl: String? = null,
    val isSystemChannel: Boolean = false,
    val isVerified: Boolean = false,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isArchived: Boolean = false,
    val unreadCount: Int = 0,
    val lastMessagePreview: String = "",
    val lastMessageAtEpochMs: Long = System.currentTimeMillis(),
    val draftText: String = "",
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val chatId: String,
    val senderId: String,
    val isOutgoing: Boolean,
    val contentType: String = "text", // text|voice|video|round_video|sticker|gif|file|location|poll|contact|flash|missed_call|game
    val plaintextPreview: String,
    val ciphertextBase64: String,
    val ratchetHeaderBase64: String,
    val mediaUri: String? = null,
    val mediaKeyBase64: String? = null,
    val mediaIvBase64: String? = null,
    val durationMs: Long = 0L,
    val fileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val locationLat: Double? = null,
    val locationLng: Double? = null,
    val pollJson: String? = null,
    val contactBid: String? = null,
    val contactName: String? = null,
    val replyToId: String? = null,
    val replyPreview: String? = null,
    val state: String = "sent", // pending|sent|delivered|read
    val isPinned: Boolean = false,
    val blinkedByMe: Boolean = false,
    val blinkCount: Int = 0,
    val reactionsJson: String = "",
    val isSilent: Boolean = false,
    val effectType: String? = null,
    val viewOnce: Boolean = false,
    val viewed: Boolean = false,
    val isEdited: Boolean = false,
    val mimeType: String? = null,
    val expiresAtEpochMs: Long? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Serializable
data class PollData(
    val question: String,
    val multiSelect: Boolean = false,
    val options: List<PollOption>,
)

@Serializable
data class PollOption(
    val id: String,
    val text: String,
    val votes: Int = 0,
    val selectedByMe: Boolean = false,
)

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey val id: String,
    val bID: String,
    val nickname: String,
    val phoneNumber: String? = null,
    val avatarUrl: String? = null,
    val identityKey: String,
    val isAdded: Boolean = true,
    val isOnBlik: Boolean = false,
    val fromDeviceContacts: Boolean = false,
    val isOnline: Boolean = false,
    val lastSeenEpochMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "call_history")
data class CallHistoryEntity(
    @PrimaryKey val id: String,
    val peerId: String,
    val peerBid: String,
    val peerName: String,
    val peerPhone: String? = null,
    val peerAvatarUrl: String? = null,
    val isVideo: Boolean = false,
    val direction: String = "outgoing", // outgoing | incoming | missed
    val durationSec: Int = 0,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "device_sessions")
data class DeviceSessionEntity(
    @PrimaryKey val id: String,
    val deviceName: String,
    val platform: String,
    val lastActiveEpochMs: Long,
    val isCurrent: Boolean,
)

@Entity(tableName = "moments")
data class MomentEntity(
    @PrimaryKey val id: String,
    val authorId: String,
    val authorName: String,
    val authorBid: String,
    val caption: String,
    val mediaUri: String? = null,
    val accentHex: Long = 0xFF00C9B7,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val expiresAtEpochMs: Long = System.currentTimeMillis() + 86_400_000L,
    val viewed: Boolean = false,
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats WHERE isArchived = 0 ORDER BY isSystemChannel DESC, isPinned DESC, lastMessageAtEpochMs DESC")
    fun observeChats(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats WHERE isArchived = 1 ORDER BY lastMessageAtEpochMs DESC")
    fun observeArchivedChats(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats WHERE id = :chatId LIMIT 1")
    fun observeChat(chatId: String): Flow<ChatEntity?>

    @Query("SELECT * FROM chats WHERE id = :chatId LIMIT 1")
    suspend fun getChat(chatId: String): ChatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(chat: ChatEntity)

    @Query("UPDATE chats SET isPinned = :pinned WHERE id = :chatId")
    suspend fun setPinned(chatId: String, pinned: Boolean)

    @Query("UPDATE chats SET isMuted = :muted WHERE id = :chatId")
    suspend fun setMuted(chatId: String, muted: Boolean)

    @Query("UPDATE chats SET isArchived = :archived WHERE id = :chatId")
    suspend fun setArchived(chatId: String, archived: Boolean)

    @Query("UPDATE chats SET unreadCount = 0 WHERE id = :chatId")
    suspend fun markRead(chatId: String)

    @Query("UPDATE chats SET draftText = :draftText WHERE id = :chatId")
    suspend fun updateDraft(chatId: String, draftText: String)

    @Query("UPDATE chats SET peerId = 'system_blik_alerts', peerName = 'Blik Alerts' WHERE id = 'chat_blink_alerts' OR LOWER(peerName) LIKE '%blink alerts%'")
    suspend fun migrateLegacyAlertsName()

    @Query("DELETE FROM chats WHERE id = :chatId")
    suspend fun deleteChat(chatId: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAtEpochMs ASC")
    fun observeMessages(chatId: String): Flow<List<MessageEntity>>

    @Query("SELECT COUNT(*) FROM messages WHERE isOutgoing = 1")
    fun observeSentCount(): Flow<Int>

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun getMessage(id: String): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: MessageEntity)

    @Query("UPDATE messages SET state = :state WHERE id = :id")
    suspend fun updateState(id: String, state: String)

    @Query("UPDATE messages SET blinkedByMe = :blinked, blinkCount = :count WHERE id = :id")
    suspend fun updateBlink(id: String, blinked: Boolean, count: Int)

    @Query("UPDATE messages SET reactionsJson = :reactionsJson WHERE id = :id")
    suspend fun updateReactions(id: String, reactionsJson: String)

    @Query("UPDATE messages SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE messages SET viewed = 1, plaintextPreview = '', ciphertextBase64 = '' WHERE id = :id")
    suspend fun markFlashViewedAndShred(id: String)

    @Query("UPDATE messages SET pollJson = :pollJson WHERE id = :id")
    suspend fun updatePoll(id: String, pollJson: String)

    @Query("UPDATE messages SET plaintextPreview = :plaintext, ciphertextBase64 = :ciphertext, ratchetHeaderBase64 = :header, isEdited = 1 WHERE id = :id")
    suspend fun editMessage(id: String, plaintext: String, ciphertext: String, header: String)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessage(id: String)

    @Query("DELETE FROM messages WHERE expiresAtEpochMs IS NOT NULL AND expiresAtEpochMs <= :nowEpochMs")
    suspend fun deleteExpired(nowEpochMs: Long)

    @Query("DELETE FROM messages WHERE chatId = :chatId")
    suspend fun deleteForChat(chatId: String)
}

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY isOnBlik DESC, isOnline DESC, nickname ASC")
    fun observeContacts(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE bID LIKE '%' || :q || '%' OR nickname LIKE '%' || :q || '%' OR IFNULL(phoneNumber, '') LIKE '%' || :q || '%' ORDER BY nickname ASC")
    fun searchContacts(q: String): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE id = :id LIMIT 1")
    suspend fun getContactById(id: String): ContactEntity?

    @Query("SELECT * FROM contacts WHERE LOWER(bID) = LOWER(:bid) LIMIT 1")
    suspend fun getContactByBid(bid: String): ContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(contacts: List<ContactEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(contact: ContactEntity)

    @Query("UPDATE contacts SET isAdded = :added WHERE id = :id")
    suspend fun setAdded(id: String, added: Boolean)

    @Query("DELETE FROM contacts WHERE id IN ('peer_alina', 'peer_timur', 'peer_elena', 'peer_marcus')")
    suspend fun deleteSeededFakeContacts()
}

@Dao
interface CallHistoryDao {
    @Query("SELECT * FROM call_history ORDER BY createdAtEpochMs DESC")
    fun observeCallHistory(): Flow<List<CallHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(call: CallHistoryEntity)

    @Query("UPDATE call_history SET direction = :direction, durationSec = :durationSec WHERE id = :id")
    suspend fun updateOutcome(id: String, direction: String, durationSec: Int)

    @Query("DELETE FROM call_history WHERE id = :id")
    suspend fun deleteCall(id: String)

    @Query("DELETE FROM call_history")
    suspend fun clearAll()
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM device_sessions ORDER BY isCurrent DESC, lastActiveEpochMs DESC")
    fun observeSessions(): Flow<List<DeviceSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sessions: List<DeviceSessionEntity>)

    @Query("DELETE FROM device_sessions WHERE id = :id")
    suspend fun deleteSession(id: String)
}

@Dao
interface MomentDao {
    @Query("SELECT * FROM moments WHERE expiresAtEpochMs > :nowEpochMs ORDER BY createdAtEpochMs DESC")
    fun observeActiveMoments(nowEpochMs: Long): Flow<List<MomentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(moment: MomentEntity)

    @Query("UPDATE moments SET viewed = 1 WHERE id = :id")
    suspend fun markViewed(id: String)

    @Query("DELETE FROM moments WHERE expiresAtEpochMs <= :nowEpochMs")
    suspend fun deleteExpired(nowEpochMs: Long)

    @Query("DELETE FROM moments WHERE id IN ('moment_alina_1', 'moment_timur_1')")
    suspend fun deleteFakeMoments()
}
