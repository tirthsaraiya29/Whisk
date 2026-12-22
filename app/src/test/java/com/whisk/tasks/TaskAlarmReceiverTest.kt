package com.whisk.tasks

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskAlarmReceiverTest {

    @Test
    fun testTaskAlarmReceiverConstantsAndActions() {
        assertEquals("com.whisk.ACTION_TASK_REMINDER", TaskAlarmReceiver.ACTION_TASK_REMINDER)
        assertEquals("com.whisk.ACTION_COMPLETE_TASK", TaskAlarmReceiver.ACTION_COMPLETE_TASK)
        assertEquals("extra_task_id", TaskAlarmReceiver.EXTRA_TASK_ID)
        assertEquals("extra_task_title", TaskAlarmReceiver.EXTRA_TASK_TITLE)
        assertEquals("extra_note_title", TaskAlarmReceiver.EXTRA_NOTE_TITLE)
        assertEquals("extra_priority", TaskAlarmReceiver.EXTRA_PRIORITY)
        assertEquals("extra_vault_id", TaskAlarmReceiver.EXTRA_VAULT_ID)
    }
}
