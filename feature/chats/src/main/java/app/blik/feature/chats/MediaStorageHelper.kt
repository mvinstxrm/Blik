package app.blik.feature.chats

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class PersistedMediaInfo(
    val localUri: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val contentType: String, // image | video | audio | file
)

object MediaStorageHelper {

    suspend fun persistPickedUri(
        context: Context,
        uri: Uri,
        forcedType: String? = null,
    ): PersistedMediaInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            val detectedMime = cr.getType(uri).orEmpty()
            var displayName = ""
            var sizeBytes = 0L

            cr.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty()
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(detectedMime)
            val extFromName = displayName.substringAfterLast('.', "").takeIf { it.length in 1..6 }
            val finalExt = (extFromName ?: extFromMime ?: "bin").lowercase()

            val contentType = forcedType ?: when {
                detectedMime.startsWith("image/") -> "image"
                detectedMime.startsWith("video/") -> "video"
                detectedMime.startsWith("audio/") -> "audio"
                finalExt in setOf("jpg", "jpeg", "png", "webp", "gif", "heic") -> "image"
                finalExt in setOf("mp4", "mov", "mkv", "webm", "3gp") -> "video"
                finalExt in setOf("mp3", "m4a", "aac", "wav", "ogg", "flac", "opus") -> "audio"
                else -> "file"
            }

            val subDir = if (contentType == "file") "files" else "media"
            val dir = File(context.filesDir, subDir).apply { mkdirs() }
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "blik_$contentType.$finalExt" }
            val outFile = File(dir, "${UUID.randomUUID().toString().take(8)}_$safeName")

            cr.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

            if (sizeBytes <= 0L) {
                sizeBytes = outFile.length()
            }

            var durationMs = 0L
            var resolvedTitle = displayName.ifBlank { safeName }
            if (contentType == "video" || contentType == "audio") {
                val mmr = MediaMetadataRetriever()
                runCatching {
                    mmr.setDataSource(outFile.absolutePath)
                    durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    if (contentType == "audio") {
                        val metaTitle = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
                        val metaArtist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                        if (!metaTitle.isNullOrBlank()) {
                            resolvedTitle = if (!metaArtist.isNullOrBlank()) "$metaArtist — $metaTitle" else metaTitle
                        }
                    }
                }
                runCatching { mmr.release() }
            }

            PersistedMediaInfo(
                localUri = outFile.toURI().toString(),
                displayName = resolvedTitle,
                mimeType = detectedMime.ifBlank { MimeTypeMap.getSingleton().getMimeTypeFromExtension(finalExt) ?: "*/*" },
                sizeBytes = sizeBytes,
                durationMs = durationMs,
                contentType = contentType,
            )
        }.getOrNull()
    }

    fun openWithSystem(context: Context, uriString: String?, mimeType: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return runCatching {
            val parsed = Uri.parse(uriString)
            val shareUri = if (parsed.scheme == "file" || uriString.startsWith("/")) {
                val file = File(parsed.path ?: uriString)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } else {
                parsed
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(shareUri, mimeType?.takeIf { it.isNotBlank() } ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open"))
            true
        }.getOrDefault(false)
    }

    fun shareMedia(context: Context, uriString: String?, mimeType: String?, label: String): Boolean {
        if (uriString.isNullOrBlank()) return false
        return runCatching {
            val parsed = Uri.parse(uriString)
            val shareUri = if (parsed.scheme == "file" || uriString.startsWith("/")) {
                val file = File(parsed.path ?: uriString)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } else {
                parsed
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_TEXT, label)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share"))
            true
        }.getOrDefault(false)
    }

    suspend fun saveToGallery(context: Context, uriString: String?, mimeType: String?, fileName: String?): Boolean =
        withContext(Dispatchers.IO) {
            if (uriString.isNullOrBlank()) return@withContext false
            runCatching {
                val parsed = Uri.parse(uriString)
                val isVideo = mimeType?.startsWith("video/") == true || uriString.endsWith(".mp4", ignoreCase = true)
                val collection = if (isVideo) {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
                    ?: if (isVideo) "video/mp4" else "image/jpeg"
                val name = fileName?.takeIf { it.isNotBlank() }
                    ?: if (isVideo) "blik_${System.currentTimeMillis()}.mp4" else "blik_${System.currentTimeMillis()}.jpg"

                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val rel = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "$rel/Blik")
                    }
                }
                val destUri = context.contentResolver.insert(collection, values) ?: return@withContext false
                val inputStream = if (parsed.scheme == "file" || uriString.startsWith("/")) {
                    File(parsed.path ?: uriString).inputStream()
                } else {
                    context.contentResolver.openInputStream(parsed)
                } ?: return@withContext false

                inputStream.use { input ->
                    context.contentResolver.openOutputStream(destUri)?.use { output ->
                        input.copyTo(output)
                    }
                }
                true
            }.getOrDefault(false)
        }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format("%.1f MB", mb)
            kb >= 1.0 -> String.format("%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return String.format("%02d:%02d", m, s)
    }
}
