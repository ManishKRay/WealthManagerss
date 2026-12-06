package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.preferences.AppPreferencesRepository
import com.example.domain.AdvancedFinanceCalculators
import com.example.domain.FinanceCalculators
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

class BillReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                OfflineReminderScheduler.checkAndPostReminders(context, isManualTest = false)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

object OfflineReminderScheduler {
    private const val CHANNEL_ID = "wealth_reminders"
    private const val CHANNEL_NAME = "Bills, EMIs & Renewals"
    private const val ALARM_REQUEST_CODE = 7401
    private const val NOTIF_ID_SUMMARY = 7402

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Offline reminders for upcoming credit card due dates, EMIs, subscriptions, warranties, and renewals."
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun scheduleDailyReminders(context: Context, enabled: Boolean) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, BillReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (!enabled) {
            am.cancel(pi)
            return
        }
        ensureChannel(context)
        val nextRun = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        am.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            nextRun.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            pi
        )
    }

    suspend fun checkAndPostReminders(context: Context, isManualTest: Boolean): Int {
        if (!hasNotificationPermission(context)) return 0
        ensureChannel(context)

        val prefs = AppPreferencesRepository(context).readSnapshotSync()
        FinanceCalculators.setCurrency(prefs.currencyCode)
        val db = AppDatabase.getInstance(context)

        val events = AdvancedFinanceCalculators.buildUpcomingTimeline(
            bankAccounts = db.bankAccountDao().getAllOnce(),
            investments = db.investmentDao().getAllOnce(),
            insurancePolicies = db.insuranceDao().getAllOnce(),
            loans = db.loanDao().getAllOnce(),
            recurringItems = db.recurringItemDao().getAllOnce(),
            maxDays = 3L
        )

        val now = System.currentTimeMillis()
        val threeDaysMs = TimeUnit.DAYS.toMillis(3)
        val dueSubs = db.subscriptionDao().getAllOnce().filter {
            it.isActive && it.nextBillingMillis in (now - TimeUnit.DAYS.toMillis(1))..(now + threeDaysMs)
        }
        val dueDocs = db.documentVaultDao().getAllOnce().filter {
            it.expiryDateMillis in now..(now + TimeUnit.DAYS.toMillis(7))
        }
        val dueLockers = db.bankLockerDao().getAllOnce().filter {
            it.nextRentDueMillis in now..(now + TimeUnit.DAYS.toMillis(7))
        }
        val duePropertyTaxes = db.propertyDao().getAllOnce().filter {
            it.nextTaxDueMillis in now..(now + TimeUnit.DAYS.toMillis(7))
        }

        val lines = buildList {
            events.forEach { ev ->
                val dayLabel = if (ev.daysUntil <= 0) "Today" else "in ${ev.daysUntil}d"
                add("• ${ev.title} ($dayLabel) — ${FinanceCalculators.formatCompactInr(ev.amount)}")
            }
            dueSubs.forEach { sub ->
                val d = TimeUnit.MILLISECONDS.toDays((sub.nextBillingMillis - now).coerceAtLeast(0L))
                val dayLabel = if (d <= 0L) "Today" else "in ${d}d"
                add("• ${sub.name} renewal ($dayLabel) — ${FinanceCalculators.formatCompactInr(sub.amount)}")
            }
            dueDocs.forEach { doc ->
                val d = TimeUnit.MILLISECONDS.toDays((doc.expiryDateMillis - now).coerceAtLeast(0L))
                add("• ${doc.title} expires in ${d}d")
            }
            dueLockers.forEach { locker ->
                val d = TimeUnit.MILLISECONDS.toDays((locker.nextRentDueMillis - now).coerceAtLeast(0L))
                val dayLabel = if (d <= 0L) "Today" else "in ${d}d"
                add("• ${locker.bankName} Locker Rent ($dayLabel) — ${FinanceCalculators.formatCompactInr(locker.annualRent)}")
            }
            duePropertyTaxes.forEach { prop ->
                val d = TimeUnit.MILLISECONDS.toDays((prop.nextTaxDueMillis - now).coerceAtLeast(0L))
                val dayLabel = if (d <= 0L) "Today" else "in ${d}d"
                add("• ${prop.name} Property Tax ($dayLabel) — ${FinanceCalculators.formatCompactInr(prop.annualPropertyTax)}")
            }
        }

        if (lines.isEmpty() && !isManualTest) return 0

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            7403,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (lines.isEmpty()) {
            "All Clear — No Bills Due in Next 3 Days"
        } else {
            "${lines.size} Upcoming Bill / Renewal Reminder(s)"
        }
        val body = if (lines.isEmpty()) {
            "Offline reminders are active. You'll be notified 3 days before EMIs, cards, and renewals."
        } else {
            lines.take(5).joinToString("\n")
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(lines.firstOrNull() ?: body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_SUMMARY, notif)
        }
        return lines.size
    }
}
