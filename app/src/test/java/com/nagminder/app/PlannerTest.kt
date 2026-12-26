package com.nagminder.app

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

private val ZONE: ZoneId = ZoneId.of("America/New_York")
private val MONDAY: LocalDate = LocalDate.of(2026, 12, 21)
private const val ID = "task-1"
private val TASK = Task(
    id = ID,
    name = "Trash",
    days = setOf(DayOfWeek.MONDAY),
    time = LocalTime.of(10, 0),
    createdAt = LocalDateTime.of(2026, 12, 1, 8, 0),
)
private val SETTINGS = Settings()
private val LATE = Settings(cutoff = LocalTime.of(1, 0))
private val EARLY = Settings(quietUntil = LocalTime.MIDNIGHT)

private fun at(hour: Int, minute: Int = 0, date: LocalDate = MONDAY): ZonedDateTime =
    date.atTime(hour, minute).atZone(ZONE)

private fun doneAt(hour: Int, minute: Int = 0) = listOf(Completion(ID, MONDAY, MONDAY.atTime(hour, minute)))

/** Tests for the planner */
internal class PlannerTest {

    @Test
    fun planTestBeforeFirstAlert() {
        val plan = plan(listOf(TASK), emptyList(), SETTINGS, at(9, 59))

        assertThat(plan.postNow).isEmpty()
        assertThat(plan.nextWake).isEqualTo(at(10))
    }

    @ParameterizedTest(name = "{0}:{1} is reminder {2}, next at {3}:00")
    @CsvSource("10, 0, 1, 11", "10, 59, 1, 11", "11, 0, 2, 12", "13, 0, 4, 14")
    fun planTestRepeats(hour: Int, minute: Int, count: Int, nextHour: Int) {
        val plan = plan(listOf(TASK), emptyList(), SETTINGS, at(hour, minute))

        assertThat(plan.postNow).containsExactly(Due(TASK, MONDAY, count, at(10)))
        assertThat(plan.clearNow).isEmpty()
        assertThat(plan.nextWake).isEqualTo(at(nextHour))
    }

    @Test
    fun planTestDone() {
        val plan = plan(listOf(TASK), doneAt(10, 30), SETTINGS, at(10, 30))

        assertThat(plan.postNow).isEmpty()
        assertThat(plan.clearNow).containsExactly(ID)
        assertThat(plan.nextWake).isEqualTo(at(10, date = MONDAY.plusWeeks(1)))
    }

    @Test
    fun planTestNagOff() {
        val once = TASK.copy(nag = false, alertStyle = AlertStyle.ALARM)

        val first = plan(listOf(once), emptyList(), SETTINGS, at(10))
        val later = plan(listOf(once), emptyList(), SETTINGS, at(13), mapOf(ID to at(10).toInstant()))

        assertThat(first.postNow.map(Due::count)).containsExactly(1)
        assertThat(later.postNow).isEmpty()
        assertThat(later.clearNow).isEmpty()
        // The only wake left is the one that clears the notification
        assertThat(later.nextWake).isEqualTo(at(0, date = MONDAY.plusDays(1)))
        assertThat(later.nextWakeIsAlarm).isFalse()
    }

    @Test
    fun planTestQuietHours() {
        val early = TASK.copy(time = LocalTime.of(7, 0))

        val quiet = plan(listOf(early), emptyList(), SETTINGS, at(8, 59))
        val after = plan(listOf(early), emptyList(), SETTINGS, at(9))

        assertThat(quiet.postNow).isEmpty()
        assertThat(quiet.nextWake).isEqualTo(at(9))
        assertThat(after.postNow).containsExactly(Due(early, MONDAY, 1, at(9)))
    }

    @Test
    fun planTestAlarmIgnoresQuietHours() {
        val alarm = TASK.copy(time = LocalTime.of(7, 0), alertStyle = AlertStyle.ALARM)

        val plan = plan(listOf(alarm), emptyList(), SETTINGS, at(7))

        assertThat(plan.postNow).containsExactly(Due(alarm, MONDAY, 1, at(7)))
        assertThat(plan.nextWake).isEqualTo(at(8))
    }

    @ParameterizedTest(name = "snoozed at {0}:{1} with cutoff {2} ends at {3}")
    @CsvSource(
        "10, 5, 00:00, 2026-12-21T11:05",
        "23, 40, 00:00, 2026-12-22T00:00",
        "21, 30, 22:00, 2026-12-21T22:00",
        "23, 40, 01:00, 2026-12-22T00:40",
    )
    fun snoozeEndTest(hour: Int, minute: Int, cutoff: LocalTime, expected: LocalDateTime) {
        val end = snoozeEnd(TASK, emptyList(), SETTINGS.copy(cutoff = cutoff), at(hour, minute))

        assertThat(end).isEqualTo(expected.atZone(ZONE))
    }

    @Test
    fun snoozeEndTestNotReminding() {
        val nextMorning = at(6, 45, MONDAY.plusDays(1))
        val alarm = TASK.copy(
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY), time = LocalTime.of(7, 0), alertStyle = AlertStyle.ALARM,
        )

        // Monday's alarm page is still open on Tuesday, just before Tuesday's alarm
        assertThat(snoozeEnd(alarm, emptyList(), SETTINGS, nextMorning)).isNull()
        assertThat(snoozeEnd(TASK, doneAt(10, 30), SETTINGS, at(11))).isNull()
        assertThat(snoozeEnd(TASK, emptyList(), SETTINGS, nextMorning)).isNull()
    }

    @Test
    fun planTestAlarmAtMidnight() {
        val alarm = TASK.copy(
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
            time = LocalTime.MIDNIGHT,
            alertStyle = AlertStyle.ALARM,
        )

        // Monday's cutoff and Tuesday's alarm are the same moment
        val plan = plan(listOf(alarm), emptyList(), SETTINGS, at(23, 30))

        assertThat(plan.nextWake).isEqualTo(at(0, date = MONDAY.plusDays(1)))
        assertThat(plan.nextWakeIsAlarm).isTrue()
    }

    @Test
    fun planTestSnoozedOvernightStartsAgainNextDay() {
        val tuesday = MONDAY.plusDays(1)
        val weekdays = TASK.copy(
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY),
        )
        val snoozed = mapOf(ID to requireNotNull(snoozeEnd(weekdays, emptyList(), SETTINGS, at(23, 40))).toInstant())

        val midnight = plan(listOf(weekdays), emptyList(), SETTINGS, at(0, date = tuesday), snoozedUntil = snoozed)
        val morning = plan(listOf(weekdays), emptyList(), SETTINGS, at(10, date = tuesday), snoozedUntil = snoozed)

        assertThat(midnight.postNow).isEmpty()
        assertThat(midnight.nextWake).isEqualTo(at(10, date = tuesday))
        assertThat(morning.postNow).containsExactly(Due(weekdays, tuesday, 1, at(10, date = tuesday)))
    }

    @Test
    fun planTestMidnightCutoff() {
        val midnight = at(0, date = MONDAY.plusDays(1))

        val last = plan(listOf(TASK), emptyList(), SETTINGS, at(23))
        val after = plan(listOf(TASK), emptyList(), SETTINGS, midnight, mapOf(ID to at(23).toInstant()))

        assertThat(last.postNow.map(Due::count)).containsExactly(14)
        assertThat(last.nextWake).isEqualTo(midnight)
        assertThat(after.postNow).isEmpty()
        assertThat(after.clearNow).containsExactly(ID)
        val occurrence = requireNotNull(occurrence(TASK, MONDAY, SETTINGS, ZONE))
        assertThat(occurrence.state(emptyList(), SETTINGS, midnight)).isEqualTo(OccurrenceState.Missed)
    }

    @Test
    fun planTestEarlierCutoff() {
        val settings = SETTINGS.copy(cutoff = LocalTime.of(22, 0))

        val last = plan(listOf(TASK), emptyList(), settings, at(21))
        val after = plan(listOf(TASK), emptyList(), settings, at(22))

        assertThat(last.postNow).hasSize(1)
        assertThat(last.nextWake).isEqualTo(at(22))
        assertThat(after.postNow).isEmpty()
        assertThat(after.clearNow).containsExactly(ID)
        assertThat(after.nextWake).isEqualTo(at(10, date = MONDAY.plusWeeks(1)))
    }

    @Test
    fun planTestNotDueToday() {
        val thursday = TASK.copy(days = setOf(DayOfWeek.THURSDAY, DayOfWeek.SUNDAY))

        val plan = plan(listOf(thursday), emptyList(), SETTINGS, at(12))

        assertThat(plan.postNow).isEmpty()
        assertThat(plan.nextWake).isEqualTo(at(10, date = MONDAY.plusDays(3)))
    }

    @Test
    fun planTestPausedAndDeleted() {
        val alerted = mapOf(ID to at(11).toInstant(), "deleted" to at(11).toInstant())

        val plan = plan(listOf(TASK.copy(enabled = false)), emptyList(), SETTINGS, at(11, 30), alerted)

        assertThat(plan).isEqualTo(Plan(emptyList(), listOf(ID, "deleted"), null, false))
    }

    @Test
    fun planTestPhoneWasOff() {
        val plan = plan(listOf(TASK), emptyList(), SETTINGS, at(14, 30))

        assertThat(plan.postNow).containsExactly(Due(TASK, MONDAY, 5, at(10)))
        assertThat(plan.nextWake).isEqualTo(at(15))
    }

    @ParameterizedTest(name = "alerted {0}:{1}, now {2}:{3}, posts {4}")
    @CsvSource(
        // Opening the app between repeats stays quiet
        "11, 0, 11, 30, false",
        // A late alert still leaves the next repeat on schedule
        "10, 40, 11, 0, true",
        // The clock was moved back
        "15, 0, 11, 30, true",
    )
    fun planTestAlreadyAlerted(alertHour: Int, alertMinute: Int, hour: Int, minute: Int, posts: Boolean) {
        val alerted = mapOf(ID to at(alertHour, alertMinute).toInstant())

        val plan = plan(listOf(TASK), emptyList(), SETTINGS, at(hour, minute), alerted)

        assertThat(plan.postNow.isNotEmpty()).isEqualTo(posts)
        assertThat(plan.clearNow).isEmpty()
    }

    @ParameterizedTest(name = "{0} has {1} hours")
    @CsvSource("2026-03-08, 23", "2026-11-01, 25", "2026-12-20, 24")
    fun planTestDaylightSaving(date: LocalDate, hours: Int) {
        val task = TASK.copy(days = setOf(DayOfWeek.SUNDAY), time = LocalTime.MIDNIGHT)
        val alerts = mutableListOf<ZonedDateTime>()
        var now = date.atStartOfDay(ZONE)

        // Follow the wakes through the day the way the app does
        while (now.toLocalDate() == date) {
            val alerted = alerts.lastOrNull()?.let { last -> mapOf(ID to last.toInstant()) } ?: emptyMap()
            val plan = plan(listOf(task), emptyList(), EARLY, now, alerted)
            if (plan.postNow.isNotEmpty()) alerts += now
            assertThat(plan.postNow.map(Due::count)).containsExactly(alerts.size)
            now = requireNotNull(plan.nextWake)
        }

        assertThat(alerts).hasSize(hours)
        assertThat(alerts.zipWithNext(Duration::between)).containsOnly(Duration.ofHours(1))
    }

    @ParameterizedTest(name = "{0} at 10:00 stays at 10:00")
    @CsvSource("2026-03-08", "2026-11-01")
    fun planTestDaylightSavingFirstAlert(date: LocalDate) {
        val plan = plan(listOf(TASK.copy(days = setOf(DayOfWeek.SUNDAY))), emptyList(), SETTINGS, at(0, date = date))

        assertThat(plan.nextWake).isEqualTo(at(10, date = date))
    }

    @ParameterizedTest(name = "alarm task at {0}:00, alarm wake: {1}")
    @CsvSource("10, true", "11, false", "9, true")
    fun planTestSeveralTasks(alarmHour: Int, expected: Boolean) {
        val alarm = TASK.copy(id = "alarm", time = LocalTime.of(alarmHour, 0), alertStyle = AlertStyle.ALARM)

        val plan = plan(listOf(TASK, alarm), emptyList(), SETTINGS, at(8))

        assertThat(plan.nextWake).isEqualTo(at(minOf(alarmHour, 10)))
        assertThat(plan.nextWakeIsAlarm).isEqualTo(expected)
    }

    @ParameterizedTest(name = "at {0}:{1}, posts: {2}, next at {3}:{4}")
    @CsvSource("10, 20, false, 10, 45", "10, 45, true, 11, 0", "9, 0, false, 10, 0")
    fun planTestSnoozed(hour: Int, minute: Int, posts: Boolean, nextHour: Int, nextMinute: Int) {
        val snoozed = mapOf(ID to at(10, 45).toInstant())

        val plan = plan(listOf(TASK), emptyList(), SETTINGS, at(hour, minute), snoozedUntil = snoozed)

        assertThat(plan.postNow.isNotEmpty()).isEqualTo(posts)
        assertThat(plan.clearNow.isEmpty()).isEqualTo(posts)
        assertThat(plan.nextWake).isEqualTo(at(nextHour, nextMinute))
    }

    @Test
    fun planTestSnoozedOnce() {
        val once = TASK.copy(nag = false, alertStyle = AlertStyle.ALARM)

        val plan = plan(
            listOf(once), emptyList(), SETTINGS, at(10, 20), snoozedUntil = mapOf(ID to at(10, 45).toInstant()),
        )

        assertThat(plan.nextWake).isEqualTo(at(10, 45))
        assertThat(plan.nextWakeIsAlarm).isTrue()
    }

    @Test
    fun planTestSnoozedPastCutoff() {
        val midnight = at(0, date = MONDAY.plusDays(1))
        val snoozed = mapOf(ID to midnight.plusMinutes(20).toInstant())

        val plan = plan(listOf(TASK), emptyList(), SETTINGS, at(23, 50), snoozedUntil = snoozed)

        assertThat(plan.nextWake).isEqualTo(midnight)
    }

    @Test
    fun planTestSnoozedBeforeClockMovedBack() {
        val snoozed = mapOf(ID to at(18).toInstant())

        assertThat(plan(listOf(TASK), emptyList(), SETTINGS, at(12), snoozedUntil = snoozed).postNow).hasSize(1)
    }

    @Test
    fun planTestDateWindow() {
        val start = MONDAY.plusWeeks(10)
        val season = TASK.copy(window = DateWindow(start, start.plusWeeks(1)))
        val lastDay = start.plusWeeks(1)

        val before = plan(listOf(season), emptyList(), SETTINGS, at(12))
        val last = plan(listOf(season), emptyList(), SETTINGS, at(12, date = lastDay))
        val after = plan(listOf(season), emptyList(), SETTINGS, at(12, date = lastDay.plusDays(1)))

        assertThat(before.postNow).isEmpty()
        assertThat(before.nextWake).isEqualTo(at(10, date = start))
        assertThat(last.postNow).hasSize(1)
        assertThat(after).isEqualTo(Plan(emptyList(), listOf(ID), null, false))
        assertThat(season.hasDaysLeft(MONDAY)).isTrue()
        assertThat(season.hasDaysLeft(lastDay.plusDays(1))).isFalse()
    }

    @Test
    fun scheduledTasksTestGroupDatesWin() {
        val season = DateWindow(MONDAY, MONDAY.plusWeeks(8))
        val grouped = TASK.copy(groupId = "league")
        val data = AppData(listOf(grouped, TASK), groups = listOf(Group("league", "Spring League", season)))

        assertThat(data.scheduledTasks).containsExactly(grouped.copy(window = season), TASK)
    }

    @Test
    fun planTestCutoffAfterMidnight() {
        val tuesday = MONDAY.plusDays(1)

        val late = plan(listOf(TASK), emptyList(), LATE, at(0, 30, tuesday), mapOf(ID to at(23).toInstant()))
        val done = plan(listOf(TASK), doneAt(23, 30), LATE, at(0, 30, tuesday))
        val over = plan(listOf(TASK), emptyList(), LATE, at(1, date = tuesday))

        // Still Monday's reminder, so marking it done has to complete Monday
        assertThat(late.postNow).containsExactly(Due(TASK, MONDAY, 15, at(10)))
        assertThat(late.nextWake).isEqualTo(at(1, date = tuesday))
        assertThat(done.postNow).isEmpty()
        assertThat(over.postNow).isEmpty()
        assertThat(over.clearNow).containsExactly(ID)
        assertThat(over.nextWake).isEqualTo(at(10, date = MONDAY.plusWeeks(1)))
    }

    @Test
    fun planTestNextDayTakesOver() {
        val tuesday = MONDAY.plusDays(1)
        val alarm = TASK.copy(
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
            time = LocalTime.of(0, 30),
            alertStyle = AlertStyle.ALARM,
        )

        val before = plan(listOf(alarm), emptyList(), LATE, at(0, 29, tuesday))
        val after = plan(listOf(alarm), emptyList(), LATE, at(0, 30, tuesday), mapOf(ID to at(23, 30).toInstant()))

        assertThat(before.postNow.map(Due::date)).containsExactly(MONDAY)
        assertThat(before.nextWake).isEqualTo(at(0, 30, tuesday))
        assertThat(before.nextWakeIsAlarm).isTrue()
        assertThat(after.postNow).containsExactly(Due(alarm, tuesday, 1, at(0, 30, tuesday)))
    }

    @Test
    fun currentOccurrencesTest() {
        val halfPastMidnight = at(0, 30, MONDAY.plusDays(1))
        val addedNow = TASK.copy(createdAt = halfPastMidnight.toLocalDateTime())

        assertThat(currentOccurrences(TASK, LATE, halfPastMidnight).map(Occurrence::date)).containsExactly(MONDAY)
        assertThat(currentOccurrences(TASK, SETTINGS, halfPastMidnight)).isEmpty()
        assertThat(currentOccurrences(addedNow, LATE, halfPastMidnight)).isEmpty()
    }

    @Test
    fun missedOnTestCutoffAfterMidnight() {
        val data = AppData(listOf(TASK))
        val tuesday = MONDAY.plusDays(1)

        assertThat(missedOn(data, MONDAY, LATE, at(0, 59, tuesday))).isEmpty()
        assertThat(missedOn(data, MONDAY, LATE, at(1, date = tuesday))).containsExactly(TASK)
    }

    @Test
    fun missedOnTest() {
        val today = MONDAY.plusDays(1).atTime(8, 0)
        val data = AppData(
            listOf(TASK, TASK.copy(id = "new", createdAt = today), TASK.copy(id = "paused", enabled = false)),
        )

        val now = today.atZone(ZONE)
        assertThat(missedOn(data, MONDAY, SETTINGS, now)).containsExactly(TASK)
        assertThat(missedOn(data.copy(completions = doneAt(12)), MONDAY, SETTINGS, now)).isEmpty()
        assertThat(missedOn(data, MONDAY.minusDays(1), SETTINGS, now)).isEmpty()
    }

    @ParameterizedTest(name = "quiet until {0}, cutoff {1}, ok: {2}")
    @CsvSource(
        "09:00, 00:00, true",
        "09:00, 22:00, true",
        "09:00, 01:00, true",
        "09:00, 09:00, true",
        "00:00, 01:00, true",
        "14:00, 13:00, false",
        // The task is due at 14:00
        "08:00, 14:00, false",
        "00:00, 00:00, true",
    )
    fun settingsProblemTest(quietUntil: LocalTime, cutoff: LocalTime, ok: Boolean) {
        val task = TASK.copy(time = LocalTime.of(14, 0))
        val problem = settingsProblem(SETTINGS.copy(quietUntil = quietUntil, cutoff = cutoff), listOf(task))

        assertThat(problem == null).isEqualTo(ok)
    }
}
