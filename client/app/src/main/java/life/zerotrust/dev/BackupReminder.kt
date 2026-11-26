package life.zerotrust.dev

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Explicit opt-in reminders only: this service never reads files or credentials. */
class BackupReminder : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val manager=getSystemService(NotificationManager::class.java) ?: return false
        if(manager.areNotificationsEnabled()) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL,"Backup reminders",NotificationManager.IMPORTANCE_DEFAULT))
            val intent=PendingIntent.getActivity(this,1,Intent(this,MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification=Notification.Builder(this,CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_save)
                .setContentTitle("zerotrust backup reminder")
                .setContentText("Open zerotrust to select files or resume a queued snapshot.")
                .setContentIntent(intent).setAutoCancel(true).build()
            try { manager.notify(JOB_ID,notification) } catch(_: SecurityException) {}
        }
        return false
    }
    override fun onStopJob(params: JobParameters): Boolean = false
    companion object {
        private const val JOB_ID=72501
        private const val CHANNEL="backup-reminders"
        fun enabled(context: Context): Boolean =
            context.getSystemService(JobScheduler::class.java)?.getPendingJob(JOB_ID)!=null
        fun enable(context: Context,days: Int): Boolean {
            require(days in 1..7)
            val scheduler=context.getSystemService(JobScheduler::class.java) ?: return false
            val job=JobInfo.Builder(JOB_ID,ComponentName(context,BackupReminder::class.java))
                .setPeriodic(days*24L*60*60*1000)
                .setPersisted(true).build()
            return scheduler.schedule(job)==JobScheduler.RESULT_SUCCESS
        }
        fun disable(context: Context) {
            context.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
            context.getSystemService(NotificationManager::class.java)?.cancel(JOB_ID)
        }
    }
}
