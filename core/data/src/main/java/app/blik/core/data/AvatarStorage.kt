package app.blik.core.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

object AvatarStorage {
    suspend fun persistAvatarUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "avatars").apply { mkdirs() }
            val outFile = File(dir, "avatar_${UUID.randomUUID().toString().take(8)}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            if (outFile.length() > 0L) outFile.toURI().toString() else null
        }.getOrNull()
    }
}
