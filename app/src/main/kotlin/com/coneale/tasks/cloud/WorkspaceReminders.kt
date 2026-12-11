package com.coneale.tasks.cloud

import android.Manifest
import android.app.*
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.BroadcastReceiver
import java.time.Instant
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.*
import java.security.MessageDigest

internal object WorkspaceReminders {
    private const val JOB = 7129
    private const val ALARM_JOB = 7130
    private const val CHANNEL = "coneale_workspace_reminders"
    fun ensureChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Task reminders", NotificationManager.IMPORTANCE_DEFAULT))
    }
    fun canNotify(context: Context): Boolean {
        ensureChannel(context)
        val manager=context.getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE &&
            (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
    fun testNotification(context: Context) {
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!canNotify(context)) return
        val intent = PendingIntent.getActivity(context, 0, Intent(context, WorkspaceActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify("coneale-test", 1, Notification.Builder(context, CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Coneale Tasks").setContentText("Your reminder notifications are enabled.").setContentIntent(intent).setAutoCancel(true).build())
    }
    fun schedule(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (scheduler.getPendingJob(JOB) != null) return
        scheduler.schedule(JobInfo.Builder(JOB, ComponentName(context, ReminderJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15 * 60 * 1000L)
            .setPersisted(true).build())
    }
    private fun alarmIntent(context: Context) = PendingIntent.getBroadcast(context, 7131, Intent(context, ReminderAlarm::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    suspend fun plan(context: Context, client: WorkspaceClient) {
        val next = client.upcoming().minOfOrNull { Instant.parse(it.getString("at")).toEpochMilli() }
        val alarm = context.getSystemService(AlarmManager::class.java)
        val intent = alarmIntent(context)
        alarm.cancel(intent)
        if (next != null) {
            val at = maxOf(next, System.currentTimeMillis() + 1000)
            try {
                if (Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
                else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            } catch (_: SecurityException) { alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent) }
        }
    }
    fun wake(context: Context) {
        if (DeviceConnection.read(context) == null) return
        context.getSystemService(JobScheduler::class.java).schedule(JobInfo.Builder(ALARM_JOB, ComponentName(context, ReminderJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setOverrideDeadline(0).build())
    }
    fun cancel(context: Context) {
        context.getSystemService(JobScheduler::class.java).cancel(JOB)
        context.getSystemService(JobScheduler::class.java).cancel(ALARM_JOB)
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context))
        val manager = context.getSystemService(NotificationManager::class.java)
        context.getSharedPreferences("coneale_reminder_seen", Context.MODE_PRIVATE).getStringSet("events", emptySet())?.forEach { manager.cancel(it, 1) }
        context.getSharedPreferences("coneale_reminder_seen", Context.MODE_PRIVATE).edit().clear().apply()
    }
    suspend fun check(context: Context, connection: Connection) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!canNotify(context)) return
        val client = WorkspaceClient(connection)
        val rows = client.reminders()
        // A disconnect or re-pair while the request was in flight must discard its result.
        if (DeviceConnection.read(context) != connection) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Task reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val prefs = context.getSharedPreferences("coneale_reminder_seen", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("events", emptySet())!!.toMutableSet()
        for (r in rows) {
            val identity = r.getString("id") + ":" + r.getString("at")
            val tag = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray()).joinToString("") { "%02x".format(it) }
            if (tag in seen) continue
            val intent = PendingIntent.getActivity(context, 0, Intent(context, WorkspaceActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            manager.notify(tag, 1, Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Coneale Tasks")
                .setContentText(r.getString("title")).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(intent).setAutoCancel(true).build())
            seen.add(tag)
        }
        prefs.edit().putStringSet("events", seen.takeLastSafe(500)).apply()
        if (DeviceConnection.read(context) == connection) plan(context, client)
    }
    private fun Set<String>.takeLastSafe(n: Int) = toList().takeLast(n).toSet()
}
class ReminderAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { WorkspaceReminders.wake(context) }
}
class ReminderJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        val connection = DeviceConnection.read(this) ?: return false
        job = CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try { WorkspaceReminders.check(this@ReminderJob, connection); jobFinished(params, false) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { jobFinished(params, true) }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return false }
}
