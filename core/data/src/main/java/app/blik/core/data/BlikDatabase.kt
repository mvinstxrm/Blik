package app.blik.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.blik.core.crypto.SecureTokenStore
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.util.concurrent.TimeUnit

@Database(
    entities = [
        ChatEntity::class,
        MessageEntity::class,
        ContactEntity::class,
        CallHistoryEntity::class,
        DeviceSessionEntity::class,
        MomentEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class BlikDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun messageDao(): MessageDao
    abstract fun contactDao(): ContactDao
    abstract fun callHistoryDao(): CallHistoryDao
    abstract fun sessionDao(): SessionDao
    abstract fun momentDao(): MomentDao

    companion object {
        const val DB_NAME = "blik_encrypted.db"

        fun create(context: Context, tokenStore: SecureTokenStore): BlikDatabase {
            val builder = Room.databaseBuilder(
                context.applicationContext,
                BlikDatabase::class.java,
                DB_NAME,
            )
            // Bind SQLCipher with Keystore-protected passphrase when native library is loaded
            runCatching {
                System.loadLibrary("sqlcipher")
                val passphrase = tokenStore.getOrCreateDatabasePassphrase()
                builder.openHelperFactory(SupportOpenHelperFactory(passphrase))
            }
            return builder.fallbackToDestructiveMigration().build()
        }
    }
}

class DisappearingMessageWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val db = BlikAppContainer.getOrNull()?.database
            ?: BlikDatabase.create(applicationContext, app.blik.core.crypto.AndroidSecureTokenStore(applicationContext))
        val now = System.currentTimeMillis()
        db.messageDao().deleteExpired(now)
        db.momentDao().deleteExpired(now)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "blik_disappearing_sweeper"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DisappearingMessageWorker>(
                15,
                TimeUnit.MINUTES,
            ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
