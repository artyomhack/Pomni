package com.pomni.app.ui.list

import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Urgency
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ListFiltersTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")

    private fun millis(date: LocalDateTime): Long =
        date.atZone(zone).toInstant().toEpochMilli()

    private fun reminder(
        id: Long,
        dueDay: Int = 19,
        dueHour: Int = 10,
        topicId: Long? = null,
        urgency: Urgency = Urgency.NORMAL,
        completed: Boolean = false,
        completedDay: Int? = null,
        completedHour: Int? = null,
    ): Reminder = Reminder(
        id = id,
        text = "R$id",
        dueAtUtc = millis(LocalDateTime.of(2026, 12, dueDay, dueHour, 0)),
        urgency = urgency,
        topicId = topicId,
        isCompleted = completed,
        completedAtUtc = if (completed) {
            millis(LocalDateTime.of(2026, 12, completedDay ?: dueDay, completedHour ?: dueHour, 30))
        } else {
            null
        },
        createdAtUtc = 1,
    )

    @Test
    fun `empty filter keeps all reminders in order`() {
        val items = listOf(reminder(1), reminder(2, dueDay = 20))
        assertEquals(items, filterReminders(items, ReminderFilterState(), zone))
    }

    @Test
    fun `day filter matches local due date for active and completed`() {
        val items = listOf(reminder(1, dueDay = 19), reminder(2, dueDay = 20), reminder(3, dueDay = 19, completed = true))
        val result = filterReminders(items, ReminderFilterState(selectedDay = LocalDate.of(2026, 12, 19)), zone)
        assertEquals(listOf(1L, 3L), result.map { it.id })
    }

    @Test
    fun `completed reminder day filter uses completion day instead of due day`() {
        val doneNextDay = reminder(
            1,
            dueDay = 21,
            completed = true,
            completedDay = 20,
            completedHour = 15,
        )
        val activeTomorrow = reminder(2, dueDay = 21)

        assertEquals(
            listOf(1L),
            filterReminders(listOf(doneNextDay), ReminderFilterState(selectedDay = LocalDate.of(2026, 12, 20)), zone)
                .map { it.id },
        )
        assertEquals(
            emptyList<Long>(),
            filterReminders(listOf(doneNextDay), ReminderFilterState(selectedDay = LocalDate.of(2026, 12, 21)), zone)
                .map { it.id },
        )
        assertEquals(
            listOf(2L),
            filterReminders(listOf(doneNextDay, activeTomorrow), ReminderFilterState(selectedDay = LocalDate.of(2026, 12, 21)), zone)
                .map { it.id },
        )
    }

    @Test
    fun `topic filter is OR inside group and AND with urgency`() {
        val items = listOf(
            reminder(1, topicId = 10, urgency = Urgency.NORMAL),
            reminder(2, topicId = 20, urgency = Urgency.URGENT),
            reminder(3, topicId = 10, urgency = Urgency.URGENT),
            reminder(4, topicId = null, urgency = Urgency.URGENT),
        )
        val byTopic = filterReminders(items, ReminderFilterState(selectedTopicIds = setOf(10L, 20L)), zone)
        assertEquals(listOf(1L, 2L, 3L), byTopic.map { it.id })

        val combined = filterReminders(
            items,
            ReminderFilterState(selectedTopicIds = setOf(10L, 20L), selectedUrgencies = setOf(Urgency.URGENT)),
            zone,
        )
        assertEquals(listOf(2L, 3L), combined.map { it.id })
    }

    @Test
    fun `topic filter matches any of multiple reminder topics`() {
        val multi = reminder(1, topicId = null).copy(topicIds = listOf(10L, 20L))
        val legacy = reminder(2, topicId = 30L)
        val items = listOf(multi, legacy)
        assertEquals(
            listOf(1L),
            filterReminders(items, ReminderFilterState(selectedTopicIds = setOf(10L)), zone).map { it.id },
        )
        assertEquals(
            listOf(1L, 2L),
            filterReminders(items, ReminderFilterState(selectedTopicIds = setOf(10L, 30L)), zone).map { it.id },
        )
    }

    @Test
    fun `day topic and urgency filters combine`() {
        val items = listOf(
            reminder(1, dueDay = 19, topicId = 10, urgency = Urgency.IMPORTANT),
            reminder(2, dueDay = 19, topicId = 20, urgency = Urgency.IMPORTANT),
            reminder(3, dueDay = 20, topicId = 10, urgency = Urgency.IMPORTANT),
            reminder(4, dueDay = 19, topicId = 10, urgency = Urgency.URGENT),
        )
        val filter = ReminderFilterState(
            selectedDay = LocalDate.of(2026, 12, 19),
            selectedTopicIds = setOf(10L),
            selectedUrgencies = setOf(Urgency.IMPORTANT),
        )
        assertEquals(listOf(1L), filterReminders(items, filter, zone).map { it.id })
    }

    @Test
    fun `groupCompletedByDay groups by completion date newest first and sorts inside day`() {
        val items = listOf(
            reminder(1, dueDay = 18, completed = true, completedDay = 19, completedHour = 9),
            reminder(2, dueDay = 18, completed = true, completedDay = 18, completedHour = 12),
            reminder(3, dueDay = 19, completed = true, completedDay = 19, completedHour = 8),
            reminder(4, dueDay = 19, completed = true, completedDay = 19, completedHour = 8),
        )
        val groups = groupCompletedByDay(items, zone)
        assertEquals(listOf(LocalDate.of(2026, 12, 19), LocalDate.of(2026, 12, 18)), groups.map { it.day })
        assertEquals(listOf(3L, 4L, 1L), groups[0].reminders.map { it.id })
        assertEquals(listOf(2L), groups[1].reminders.map { it.id })
    }

    @Test
    fun `groupCompletedByDay falls back to due date when completedAtUtc is null`() {
        val legacy = reminder(1, dueDay = 17, completed = true).copy(completedAtUtc = null)
        val groups = groupCompletedByDay(listOf(legacy), zone)
        assertEquals(LocalDate.of(2026, 12, 17), groups.single().day)
    }

    @Test
    fun `completedOnDayCount counts only reminders completed on requested day`() {
        val items = listOf(
            reminder(1, completed = true, completedDay = 19),
            reminder(2, completed = true, completedDay = 19),
            reminder(3, completed = true, completedDay = 18),
            Reminder(
                id = 4,
                text = "R4",
                dueAtUtc = millis(LocalDateTime.of(2026, 12, 19, 10, 0)),
                isCompleted = false,
                createdAtUtc = 1,
            ),
        )
        assertEquals(2, completedOnDayCount(items, LocalDate.of(2026, 12, 19), zone))
        assertEquals(1, completedOnDayCount(items, LocalDate.of(2026, 12, 18), zone))
        assertEquals(0, completedOnDayCount(items, LocalDate.of(2026, 12, 20), zone))
    }

    @Test
    fun `alarm and photo confirmation override filters`() {
        val alarmOnly = reminder(1).copy(alarmEnabled = true)
        val photoOnly = reminder(2).copy(requirePhotoConfirmation = true)
        val both = reminder(3).copy(alarmEnabled = true, requirePhotoConfirmation = true)
        val plain = reminder(4)
        val items = listOf(alarmOnly, photoOnly, both, plain)

        assertEquals(
            listOf(1L, 3L),
            filterReminders(items, ReminderFilterState(onlyWithAlarm = true), zone).map { it.id },
        )
        assertEquals(
            listOf(2L, 3L),
            filterReminders(items, ReminderFilterState(onlyWithPhotoConfirmation = true), zone).map { it.id },
        )
        assertEquals(
            listOf(3L),
            filterReminders(
                items,
                ReminderFilterState(onlyWithAlarm = true, onlyWithPhotoConfirmation = true),
                zone,
            ).map { it.id },
        )
    }
}
