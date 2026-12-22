package com.whisk.tasks

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.whisk.MainActivity
import com.whisk.R
import com.whisk.data.local.WhiskDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TaskAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val taskTitle = intent.getStringExtra(EXTRA_TASK_TITLE) ?: "Task Reminder"
        val noteTitle = intent.getStringExtra(EXTRA_NOTE_TITLE) ?: "Whisk Vault"
        val priority = intent.getStringExtra(EXTRA_PRIORITY) ?: "P2"

        if (action == ACTION_COMPLETE_TASK) {
            CoroutineScope(Dispatchers.IO).launch {
                val app = context.applicationContext as? com.whisk.WhiskApplication
                val db = app?.database ?: WhiskDatabase.getDatabase(context)
                val task = db.taskDao().getTaskById(taskId)
                if (task != null) {
                    val note = db.noteDao().getNoteById(task.noteId)
                    val targetVaultId = intent.getStringExtra(EXTRA_VAULT_ID)
                    val activeVaultId = app?.multiVaultManager?.activeVault?.value?.id
                    val isVaultMatching = targetVaultId == null || activeVaultId == null || targetVaultId == activeVaultId
                    if (note != null && !note.isLocked && isVaultMatching) {
                        val lines = note.body.lines().toMutableList()
                        if (task.lineNumber in 1..lines.size) {
                            val lineIdx = task.lineNumber - 1
                            val updatedLine = lines[lineIdx].replace(Regex("^\\s*-\\s*\\[([ xX])\\]"), "- [x]")
                            lines[lineIdx] = updatedLine
                            db.noteDao().insertNote(note.copy(body = lines.joinToString("\n"), updatedAt = System.currentTimeMillis()))
                        }
                    }
                    db.taskDao().updateTaskStatus(taskId, true)
                }
                // Dismiss notification
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(taskId.hashCode())
            }
            return
        }

        // Show Brutalist Task Reminder Notification
        showTaskNotification(context, taskId, taskTitle, noteTitle, priority)
    }

    private fun showTaskNotification(
        context: Context,
        taskId: String,
        taskTitle: String,
        noteTitle: String,
        priority: String
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "whisk_tasks_channel"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Whisk Task Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority notifications for scheduled knowledge vault tasks"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        // Open app intent
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("EXTRA_NAV_TARGET", "tasks")
            putExtra("EXTRA_TASK_ID", taskId)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            taskId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Complete action intent
        val completeIntent = Intent(context, TaskAlarmReceiver::class.java).apply {
            action = ACTION_COMPLETE_TASK
            putExtra(EXTRA_TASK_ID, taskId)
        }
        val completePendingIntent = PendingIntent.getBroadcast(
            context,
            taskId.hashCode() + 1,
            completeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("WHISK // TASK ALERT [$priority]")
            .setContentText("$taskTitle • $noteTitle")
            .setStyle(NotificationCompat.BigTextStyle().bigText("[$priority] $taskTitle\nIn note: $noteTitle"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(android.R.drawable.checkbox_on_background, "[DONE]", completePendingIntent)
            .build()

        notificationManager.notify(taskId.hashCode(), notification)
    }

    companion object {
        const val ACTION_TASK_REMINDER = "com.whisk.ACTION_TASK_REMINDER"
        const val ACTION_COMPLETE_TASK = "com.whisk.ACTION_COMPLETE_TASK"

        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TASK_TITLE = "extra_task_title"
        const val EXTRA_NOTE_TITLE = "extra_note_title"
        const val EXTRA_PRIORITY = "extra_priority"
        const val EXTRA_VAULT_ID = "extra_vault_id"
    }
}
