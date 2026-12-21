package dev.saviola.personalworkout.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.SessionDetails
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.text.NumberFormat

@Composable
internal fun SessionCalendar(sessions: List<SessionDetails>, day: LocalDate, select: (LocalDate) -> Unit,
    close: () -> Unit, sessionRow: @Composable (SessionDetails) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val first = WeekFields.of(locale).firstDayOfWeek
    val month = YearMonth.from(day)
    val offset = Math.floorMod(month.atDay(1).dayOfWeek.value - first.value, 7)
    val byDate = remember(sessions) { sessions.groupBy { LocalDate.parse(it.localDate) } }
    val monthTitle = android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMMM")
    val fullDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
    val number = NumberFormat.getIntegerInstance(locale)
    LazyColumn {
        item {
            TextButton(onClick = close) { Text(stringResource(R.string.back_history)) }
            Text(day.format(DateTimeFormatter.ofPattern(monthTitle, locale)), style = MaterialTheme.typography.titleLarge)
            Row {
                TextButton(onClick = { select(day.minusMonths(1).withDayOfMonth(1)) }) { Text(stringResource(R.string.previous_month)) }
                TextButton(onClick = { select(day.plusMonths(1).withDayOfMonth(1)) }) { Text(stringResource(R.string.next_month)) }
            }
            Row {
                repeat(7) { column ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(first.plus(column.toLong()).getDisplayName(TextStyle.SHORT_STANDALONE, locale))
                    }
                }
            }
            val weeks = (offset + month.lengthOfMonth() + 6) / 7
            repeat(weeks) { week ->
                Row {
                    repeat(7) { column ->
                        val n = week * 7 + column - offset + 1
                        if (n !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f))
                        else {
                            val date = month.atDay(n)
                            val marked = byDate.containsKey(date)
                            val description = if (marked) stringResource(R.string.day_with_sessions, fullDate.format(date))
                                else fullDate.format(date)
                            val colors = MaterialTheme.colorScheme
                            Surface(modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.small,
                                color = if (day == date) colors.secondaryContainer else colors.surface) {
                                Box(Modifier.heightIn(min = 48.dp).selectable(day == date, role = Role.Button,
                                    onClick = { select(date) }).semantics { contentDescription = description },
                                    contentAlignment = Alignment.Center) {
                                    Text(if (marked) stringResource(R.string.calendar_mark, number.format(n)) else number.format(n))
                                }
                            }
                        }
                    }
                }
            }
            Text(fullDate.format(day), style = MaterialTheme.typography.titleMedium)
        }
        val daily = byDate[day].orEmpty()
        if (daily.isEmpty()) item { Text(stringResource(R.string.empty_day)) }
        items(daily, key = { it.id }) { sessionRow(it) }
    }
}
