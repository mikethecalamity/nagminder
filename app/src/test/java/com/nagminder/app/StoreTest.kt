package com.nagminder.app

import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

private val TODAY: LocalDate = LocalDate.of(2026, 12, 21)
private val DATA = AppData(
    tasks = listOf(
        Task(
            id = "task-1",
            name = "Trash",
            notes = "Blue bin",
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            time = LocalTime.of(7, 30),
            alertStyle = AlertStyle.ALARM,
            nag = false,
            window = DateWindow(TODAY, TODAY.plusWeeks(8)),
            groupId = "group-1",
            enabled = false,
            createdAt = LocalDateTime.of(2026, 12, 1, 8, 0),
        ),
        Task(id = "task-2", name = "Dishes", days = DayOfWeek.entries.toSet(), time = LocalTime.MIDNIGHT),
    ),
    completions = listOf(Completion("task-1", TODAY, TODAY.atTime(10, 42))),
    groups = listOf(Group("group-1", "Spring League", DateWindow(end = TODAY)), Group("group-2", "Home")),
)

/** Tests for [Store] */
internal class StoreTest {
    @TempDir
    lateinit var directory: File

    @Test
    fun loadTestRoundTrip() {
        Store.save(directory, DATA)

        assertThat(Store.load(directory)).isEqualTo(DATA)
        assertThat(directory.list()).containsExactly("data.json")
    }

    @Test
    fun loadTestSavedBeforeGroups() {
        File(directory, "data.json").writeText(
            """{"version": 1, "completions": [], "tasks": [{"id": "a", "name": "Trash", "notes": null,
                "days": ["MONDAY"], "time": "10:00", "alertStyle": "ALARM", "nag": true, "enabled": true,
                "createdAt": "2026-12-01T08:00"}]}""",
        )

        val task = Store.load(directory).tasks.single()
        assertThat(task.name).isEqualTo("Trash")
        assertThat(task.window).isEqualTo(DateWindow())
        assertThat(task.groupId).isNull()
    }

    @Test
    fun loadTestNothingSaved() {
        assertThat(Store.load(directory)).isEqualTo(AppData())
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "{\"tasks\": [", "{}",
            "{\"tasks\": [], \"completions\": [{\"taskId\": \"a\", \"date\": \"x\", \"completedAt\": \"y\"}]}",
        ],
    )
    fun loadTestCorrupt(text: String) {
        File(directory, "data.json").writeText(text)

        assertThat(Store.load(directory)).isEqualTo(AppData())
        val kept = requireNotNull(directory.listFiles()).single()
        assertThat(kept.name).matches("data\\.corrupt-\\d+\\.json")
        assertThat(kept.readText()).isEqualTo(text)
    }

    @Test
    fun pruneTest() {
        val oldest = Completion("task-1", TODAY.minusDays(90), TODAY.atStartOfDay())
        val tooOld = oldest.copy(date = TODAY.minusDays(91))

        val pruned = Store.prune(DATA.copy(completions = listOf(tooOld, oldest)), TODAY)

        assertThat(pruned).isEqualTo(DATA.copy(completions = listOf(oldest)))
    }
}
