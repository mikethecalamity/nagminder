package com.nagminder.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.format.TextStyle as DayNameStyle
import java.util.Locale

private const val ACTIVE_DAY_ALPHA = 0.16f

/**
 * Show the week as M T W T F S S, with the task's days filled and today circled
 *
 * @param days the task's days
 * @param today the current day
 */
@Composable
fun WeekStrip(days: Set<DayOfWeek>, today: DayOfWeek) {
    val spoken = days.sorted().joinToString(transform = DayOfWeek::fullName)
    Row(
        Modifier.clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DayOfWeek.entries.forEach { day ->
            // Quiet on purpose: on Home the status of a task has to stand out more than its days
            val fill = if (day in days) MaterialTheme.colorScheme.onSurface.copy(alpha = ACTIVE_DAY_ALPHA)
            else Color.Transparent
            val color = if (day in days) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant
            DayCircle(day, day == today, 24.dp, fill, color, MaterialTheme.typography.labelSmall)
        }
    }
}

/**
 * Pick the days of a task on the same strip, large enough to tap
 *
 * @param days the chosen days
 * @param today the current day
 * @param onChange called with the new days
 */
@Composable
fun WeekPicker(days: Set<DayOfWeek>, today: DayOfWeek, onChange: (Set<DayOfWeek>) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.entries.forEach { day ->
            val chosen = day in days
            Box(
                Modifier.height(48.dp)
                    .toggleable(value = chosen, role = Role.Checkbox) {
                        onChange(if (chosen) days - day else days + day)
                    }
                    .semantics { contentDescription = day.fullName() },
                contentAlignment = Alignment.Center,
            ) {
                val fill = if (chosen) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHighest
                val color = if (chosen) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant
                DayCircle(day, day == today, 40.dp, fill, color, MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun DayCircle(day: DayOfWeek, isToday: Boolean, size: Dp, fill: Color, color: Color, style: TextStyle) {
    val outline = if (isToday) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier
    Box(Modifier.size(size).background(fill, CircleShape).then(outline), contentAlignment = Alignment.Center) {
        Text(day.name.take(1), Modifier.clearAndSetSemantics { }, style = style, color = color)
    }
}

private fun DayOfWeek.fullName(): String = getDisplayName(DayNameStyle.FULL, Locale.getDefault())
