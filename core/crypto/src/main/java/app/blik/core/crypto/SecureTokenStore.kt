package app.blik.core.crypto

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom
import java.util.UUID

interface SecureTokenStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun getOrCreateInstallId(): String
    fun getOrCreateDatabasePassphrase(): ByteArray
    fun clearAll()
}

class AndroidSecureTokenStore(context: Context) : SecureTokenStore {
    private val appContext = context.applicationContext

    private val prefs: SharedPreferences by lazy {
        try {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                PREFS_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (_: Exception) {
            // Fallback for Robolectric/emulators without Keystore hardware
            appContext.getSharedPreferences(PREFS_FILE + "_fallback", Context.MODE_PRIVATE)
        }
    }

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(key) else putString(key, value)
        }.apply()
    }

    override fun getOrCreateInstallId(): String {
        val existing = getString(KEY_INSTALL_ID)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        putString(KEY_INSTALL_ID, generated)
        return generated
    }

    override fun getOrCreateDatabasePassphrase(): ByteArray {
        val existing = getString(KEY_DB_PASSPHRASE)
        if (!existing.isNullOrBlank()) {
            return Base64.decode(existing, Base64.NO_WRAP)
        }
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        putString(KEY_DB_PASSPHRASE, Base64.encodeToString(bytes, Base64.NO_WRAP))
        return bytes
    }

    override fun clearAll() {
        prefs.edit().clear().commit()
    }

    var accessToken: String?
        get() = getString(KEY_ACCESS_TOKEN)
        set(value) = putString(KEY_ACCESS_TOKEN, value)

    var refreshToken: String?
        get() = getString(KEY_REFRESH_TOKEN)
        set(value) = putString(KEY_REFRESH_TOKEN, value)

    var twoStepPasswordHash: String?
        get() = getString(KEY_TWO_STEP_HASH)
        set(value) = putString(KEY_TWO_STEP_HASH, value)

    companion object {
        private const val PREFS_FILE = "blik_secure_prefs"
        private const val KEY_INSTALL_ID = "install_id"
        private const val KEY_DB_PASSPHRASE = "db_passphrase"
        private const val KEY_ACCESS_TOKEN = "access_jwt"
        private const val KEY_REFRESH_TOKEN = "refresh_jwt"
        private const val KEY_TWO_STEP_HASH = "two_step_hash"
    }
}

class InMemorySecureTokenStore : SecureTokenStore {
    private val map = mutableMapOf<String, String>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
    override fun getOrCreateInstallId(): String = map.getOrPut("install_id") { UUID.randomUUID().toString() }
    override fun getOrCreateDatabasePassphrase(): ByteArray = ByteArray(32) { 7 }
    override fun clearAll() = map.clear()
}
