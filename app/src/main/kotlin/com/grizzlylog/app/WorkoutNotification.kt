package com.grizzlylog.app

import android.Manifest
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

/** The system renders the chronometer. No periodic service, wake lock or network task. */
object WorkoutNotification {
    const val OPEN="com.grizzlylog.app.OPEN_WORKOUT"
    const val END="com.grizzlylog.app.END_WORKOUT"
    const val PAUSE="com.grizzlylog.app.PAUSE_WORKOUT"
    const val RESUME="com.grizzlylog.app.RESUME_WORKOUT"
    const val SESSION="workout_session"
    const val STARTED="workout_started_at"
    private const val CHANNEL="ongoing_workout"
    private const val ID=4101
    fun allowed(context:Context):Boolean =
        (Build.VERSION.SDK_INT<33 || ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
    private fun action(context:Context,s:LocalSession,action:String,activity:Boolean,code:Int):PendingIntent {
        val intent=Intent(context,if(activity) MainActivity::class.java else WorkoutActionReceiver::class.java)
            .setAction(action).putExtra(SESSION,s.id).putExtra(STARTED,s.timing.startedAt!!)
        intent.data=android.net.Uri.Builder().scheme("grizzlylog").authority("workout").appendPath(s.id)
            .appendPath(s.timing.startedAt.toString()).appendPath(action).build()
        val flags=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return if(activity) PendingIntent.getActivity(context,code,intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),flags)
            else PendingIntent.getBroadcast(context,code,intent,flags)
    }
    @android.annotation.SuppressLint("MissingPermission")
    fun sync(context:Context) {
        runCatching {
            val manager=context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(NotificationChannel(CHANNEL,context.getString(R.string.workout_notification_channel),NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null,null);enableVibration(false);setShowBadge(false)
            })
            LocalTraining(context).withActive { s->
                if(s==null || !allowed(context)) { manager.cancel(ID);return@withActive }
                val time=s.timing
                val elapsed=time.elapsed(System.currentTimeMillis()) ?: 0L
                val progress=s.progress()
                val subtitle=s.day+" · "+s.week
                val builder=NotificationCompat.Builder(context,CHANNEL)
                    .setSmallIcon(R.drawable.ic_nav_training)
                    .setContentTitle(context.getString(if(time.paused) R.string.workout_paused else R.string.workout_running_title))
                    .setContentText(if(time.paused) subtitle+" · "+formatWorkoutTime(elapsed) else subtitle)
                    .setContentIntent(action(context,s,OPEN,true,1))
                    .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                    .setShowWhen(!time.paused)
                    .setWhen(System.currentTimeMillis()-elapsed)
                    .setUsesChronometer(!time.paused)
                    .setAllowSystemGeneratedContextualActions(false)
                    .addAction(0,context.getString(if(time.paused) R.string.workout_resume else R.string.workout_pause),
                        action(context,s,if(time.paused) RESUME else PAUSE,false,2))
                    .addAction(0,context.getString(R.string.finish_session_short),action(context,s,END,true,3))
                if(progress!=null && progress.second>0) {
                    builder.setSubText(context.getString(R.string.progress_sets,progress.first,progress.second))
                    builder.setProgress(progress.second,progress.first,false)
                }
                manager.notify(ID,builder.build())
            }
        }.onFailure { Diagnostics(context).event("workout_notification_failed") }
    }
}

class WorkoutActionReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        val pause=when(intent.action) {
            WorkoutNotification.PAUSE->true
            WorkoutNotification.RESUME->false
            else->return
        }
        val id=intent.getStringExtra(WorkoutNotification.SESSION) ?: return
        val started=intent.getLongExtra(WorkoutNotification.STARTED,-1)
        if(started<=0) return
        val pending=goAsync()
        val app=context.applicationContext
        Thread {
            try {
                val changed=LocalTraining(app).changeTiming(id,started,pause)
                if(changed!=null) Diagnostics(app).event(if(pause) "workout_paused" else "workout_resumed")
                WorkoutNotification.sync(app)
            } catch(_:Exception) { Diagnostics(app).event("workout_action_failed") }
            finally { pending.finish() }
        }.start()
    }
}
