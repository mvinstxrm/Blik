package app.blik.core.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.blik.core.network.OtpAutofillBus
import app.blik.core.network.SmsOtpEvent
import app.blik.core.ui.R

object SmsOtpNotifier {
    const val CHANNEL_ID = "blik_sms_otp"
    const val NOTIFICATION_ID = 4829
    const val ACTION_AUTOFILL_OTP = "app.blik.action.AUTOFILL_OTP"
    const val ACTION_COPY_OTP = "app.blik.action.COPY_OTP"
    const val EXTRA_OTP_CODE = "otp_code"

    fun showIncomingSmsNotification(context: Context, event: SmsOtpEvent): Boolean {
        val code = event.code ?: return false
        ensureChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }

        val autofillIntent = Intent(context, SmsOtpBroadcastReceiver::class.java).apply {
            action = ACTION_AUTOFILL_OTP
            putExtra(EXTRA_OTP_CODE, code)
        }
        val autofillPending = PendingIntent.getBroadcast(
            context,
            101,
            autofillIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val copyIntent = Intent(context, SmsOtpBroadcastReceiver::class.java).apply {
            action = ACTION_COPY_OTP
            putExtra(EXTRA_OTP_CODE, code)
        }
        val copyPending = PendingIntent.getBroadcast(
            context,
            102,
            copyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val body = context.getString(R.string.sms_notification_body, code)
        val smallIcon = context.applicationInfo.icon.takeIf { it != 0 }
            ?: android.R.drawable.stat_notify_chat

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(smallIcon)
            .setContentTitle("${event.sender} • SMS")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(autofillPending)
            .addAction(
                0,
                context.getString(R.string.sms_action_autofill),
                autofillPending,
            )
            .addAction(
                0,
                context.getString(R.string.sms_action_copy),
                copyPending,
            )
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun cancel(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.sms_channel_name),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.sms_channel_desc)
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }
}

class SmsOtpBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val code = intent.getStringExtra(SmsOtpNotifier.EXTRA_OTP_CODE).orEmpty()
        if (code.length != 6) return
        when (intent.action) {
            SmsOtpNotifier.ACTION_AUTOFILL_OTP -> {
                OtpAutofillBus.emit(code)
                SmsOtpNotifier.cancel(context)
            }
            SmsOtpNotifier.ACTION_COPY_OTP -> {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Blik SMS Code", code))
                OtpAutofillBus.emit(code)
                SmsOtpNotifier.cancel(context)
                Toast.makeText(context, R.string.profile_copied, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
