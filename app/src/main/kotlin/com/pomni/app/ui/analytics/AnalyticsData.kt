package com.pomni.app.ui.analytics

import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.resolvedTopicIds
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

enum class AnalyticsMode { WEEK, MONTH, YEAR, PERIOD }

/** Одно выполненное событие для аналитики (по версии выполнения). */
data class AnalyticsCompletion(
    val reminderId: Long,
    val title: String,
    val completedAtUtc: Long,
    val dueAtUtc: Long,
    val topicId: Long?,
    val topicName: String?,
    val topicColorKey: String?,
)

data class HeatmapDay(
    val date: LocalDate,
    val count: Int,
)

data class HeatmapWeek(
    val weekStart: LocalDate,
    val days: List<HeatmapDay?>,
    val monthLabel: String?,
)

data class YearHeatmap(
    val year: Int,
    val weeks: List<HeatmapWeek>,
    val counts: Map<LocalDate, Int>,
)

data class AnalyticsStats(
    val completed: Int,
    val created: Int,
    val progressPercent: Int?,
)

data class CategoryShare(
    val topicId: Long?,
    val name: String?,
    val colorKey: String?,
    val count: Int,
    val percent: Int,
)

enum class PeakTimeBucket { NIGHT, MORNING, DAY, EVENING }

data class AnalyticsInsights(
    val hasEnoughData: Boolean,
    val totalCompleted: Int,
    val peakWeekday: DayOfWeek?,
    val peakWeekdayCount: Int,
    val peakTimeBucket: PeakTimeBucket?,
    val peakTimeCount: Int,
    val comparisonPercent: Int?,
    val previousPeriodCompleted: Int,
)

data class DayAnalyticsDetail(
    val date: LocalDate,
    val completed: List<AnalyticsCompletion>,
    val created: List<Reminder>,
)

private val MONTH_SHORT = java.time.format.DateTimeFormatter.ofPattern("LLL", java.util.Locale.forLanguageTag("ru"))

private fun dayOf(millis: Long, zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

private fun inRange(date: LocalDate, from: LocalDate, to: LocalDate): Boolean =
    !date.isBefore(from) && !date.isAfter(to)

/** Собирает события выполнения из версий; выполнение относится к локальной дате completedAt. */
fun analyticsCompletions(
    active: List<Reminder>,
    completed: List<Reminder>,
    versions: List<CompletionVersion>,
    topics: List<Topic>,
): List<AnalyticsCompletion> {
    val reminderById = (active + completed).associateBy { it.id }
    val topicById = topics.associateBy { it.id }
    return versions.map { version ->
        val reminder = reminderById[version.reminderId]
        val topicId = reminder?.resolvedTopicIds?.firstOrNull()
        val topic = topicId?.let(topicById::get)
        AnalyticsCompletion(
            reminderId = version.reminderId,
            title = reminder?.text.orEmpty(),
            completedAtUtc = version.completedAtUtc,
            dueAtUtc = version.dueAtUtc,
            topicId = topic?.id,
            topicName = topic?.name,
            topicColorKey = topic?.colorKey,
        )
    }
}

fun completedCountByDate(
    completions: List<AnalyticsCompletion>,
    from: LocalDate,
    to: LocalDate,
    zone: ZoneId,
): Map<LocalDate, Int> {
    val result = mutableMapOf<LocalDate, Int>()
    completions.forEach { event ->
        val date = dayOf(event.completedAtUtc, zone)
        if (inRange(date, from, to)) result[date] = (result[date] ?: 0) + 1
    }
    return result
}

fun createdCountByDate(
    reminders: List<Reminder>,
    zone: ZoneId,
): Map<LocalDate, List<Reminder>> =
    reminders.groupBy { dayOf(it.createdAtUtc, zone) }

fun heatLevel(count: Int): Int = when {
    count <= 0 -> 0
    count == 1 -> 1
    count <= 3 -> 2
    count <= 6 -> 3
    else -> 4
}

/**
 * Непрерывная годовая лента в стиле GitHub: 52–53 недельные колонки с понедельника,
 * дни вне года и будущие даты — null (пустые клетки).
 */
fun buildYearHeatmap(
    year: Int,
    today: LocalDate,
    completions: List<AnalyticsCompletion>,
    zone: ZoneId,
): YearHeatmap {
    val jan1 = LocalDate.of(year, 1, 1)
    val dec31 = LocalDate.of(year, 12, 31)
    val start = jan1.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val counts = completedCountByDate(completions, jan1, dec31, zone)
    val weekCount = (ChronoUnit.DAYS.between(start, dec31) / 7 + 1).toInt()
    val weeks = (0 until weekCount).map { index ->
        val weekStart = start.plusWeeks(index.toLong())
        val days = (0L..6L).map { offset ->
            val date = weekStart.plusDays(offset)
            if (date.year != year || date.isAfter(today)) {
                null
            } else {
                HeatmapDay(date = date, count = counts[date] ?: 0)
            }
        }
        val firstOfMonth = days.filterNotNull().firstOrNull { it.date.dayOfMonth == 1 }
        HeatmapWeek(
            weekStart = weekStart,
            days = days,
            monthLabel = firstOfMonth?.date?.format(MONTH_SHORT)?.replace(".", ""),
        )
    }
    return YearHeatmap(year = year, weeks = weeks, counts = counts)
}

/** Сетка месяца с понедельника: null — пустая клетка до 1-го числа. */
fun buildMonthDays(month: YearMonth): List<LocalDate?> {
    val first = month.atDay(1)
    val leading = first.dayOfWeek.value - 1
    val days = month.lengthOfMonth()
    return List(leading) { null } + (1..days).map { month.atDay(it) }
}

fun weekRange(today: LocalDate): Pair<LocalDate, LocalDate> {
    val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return start to start.plusDays(6)
}

fun periodRange(end: LocalDate, days: Int): Pair<LocalDate, LocalDate> {
    val safeDays = days.coerceAtLeast(1)
    return end.minusDays((safeDays - 1).toLong()) to end
}

fun formatDateRange(from: LocalDate, to: LocalDate): String {
    val sameMonth = from.year == to.year && from.month == to.month
    val full = java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.forLanguageTag("ru"))
    return if (sameMonth) "${from.dayOfMonth}–${to.format(full)}" else {
        val fullYear = java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.forLanguageTag("ru"))
        "${from.format(fullYear)} — ${to.format(fullYear)}"
    }
}

fun analyticsStats(
    from: LocalDate,
    to: LocalDate,
    nowMillis: Long,
    completions: List<AnalyticsCompletion>,
    active: List<Reminder>,
    allReminders: List<Reminder>,
    versions: List<CompletionVersion>,
    zone: ZoneId,
): AnalyticsStats {
    val completed = completions.count { inRange(dayOf(it.completedAtUtc, zone), from, to) }
    val created = allReminders.count { inRange(dayOf(it.createdAtUtc, zone), from, to) }
    val rangeStart = from.atStartOfDay(zone).toInstant().toEpochMilli()
    val rangeEndExclusive = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    fun occurred(millis: Long) = millis in rangeStart until rangeEndExclusive && millis <= nowMillis
    val completedOccurrences = versions.count { occurred(it.dueAtUtc) }
    val pendingOccurrences = active.count { occurred(it.dueAtUtc) }
    val totalOccurrences = completedOccurrences + pendingOccurrences
    val progress = if (totalOccurrences > 0) {
        (completedOccurrences * 100.0 / totalOccurrences).roundToInt()
    } else {
        null
    }
    return AnalyticsStats(completed = completed, created = created, progressPercent = progress)
}

fun categoryShares(
    completions: List<AnalyticsCompletion>,
    from: LocalDate,
    to: LocalDate,
    zone: ZoneId,
): List<CategoryShare> {
    val inRange = completions.filter { inRange(dayOf(it.completedAtUtc, zone), from, to) }
    if (inRange.isEmpty()) return emptyList()
    val grouped = inRange.groupBy { it.topicId }
    return grouped.map { (topicId, events) ->
        val sample = events.firstOrNull()
        CategoryShare(
            topicId = topicId,
            name = if (topicId == null) null else sample?.topicName,
            colorKey = if (topicId == null) null else sample?.topicColorKey,
            count = events.size,
            percent = (events.size * 100.0 / inRange.size).roundToInt(),
        )
    }.sortedWith(compareByDescending<CategoryShare> { it.count }.thenBy { it.name ?: "" })
}

fun computeInsights(
    from: LocalDate,
    to: LocalDate,
    completions: List<AnalyticsCompletion>,
    zone: ZoneId,
): AnalyticsInsights {
    val inRange = completions.filter { inRange(dayOf(it.completedAtUtc, zone), from, to) }
    val total = inRange.size
    if (total < 3) {
        return AnalyticsInsights(
            hasEnoughData = false,
            totalCompleted = total,
            peakWeekday = null,
            peakWeekdayCount = 0,
            peakTimeBucket = null,
            peakTimeCount = 0,
            comparisonPercent = null,
            previousPeriodCompleted = 0,
        )
    }
    val byWeekday = inRange.groupBy { dayOf(it.completedAtUtc, zone).dayOfWeek }
    val (weekday, weekdayEvents) = byWeekday.maxByOrNull { it.value.size }!!
    val buckets = listOf(
        PeakTimeBucket.NIGHT to (22..23) + (0..5),
        PeakTimeBucket.MORNING to (6..11),
        PeakTimeBucket.DAY to (12..16),
        PeakTimeBucket.EVENING to (17..21),
    )
    val byHour = inRange.groupBy { Instant.ofEpochMilli(it.completedAtUtc).atZone(zone).hour }
    val bucketCounts = buckets.map { (bucket, hours) -> bucket to hours.sumOf { byHour[it]?.size ?: 0 } }
    val (peakBucket, peakCount) = bucketCounts.maxByOrNull { it.second }!!
    val days = ChronoUnit.DAYS.between(from, to) + 1
    val prevFrom = from.minusDays(days)
    val prevTo = from.minusDays(1)
    val prevCount = completions.count { inRange(dayOf(it.completedAtUtc, zone), prevFrom, prevTo) }
    val comparison = if (prevCount >= 3) {
        ((total - prevCount) * 100.0 / prevCount).roundToInt()
    } else null
    return AnalyticsInsights(
        hasEnoughData = true,
        totalCompleted = total,
        peakWeekday = weekday,
        peakWeekdayCount = weekdayEvents.size,
        peakTimeBucket = peakBucket,
        peakTimeCount = peakCount,
        comparisonPercent = comparison,
        previousPeriodCompleted = prevCount,
    )
}

fun dayDetail(
    date: LocalDate,
    completions: List<AnalyticsCompletion>,
    allReminders: List<Reminder>,
    zone: ZoneId,
): DayAnalyticsDetail {
    val completed = completions
        .filter { dayOf(it.completedAtUtc, zone) == date }
        .sortedBy { it.completedAtUtc }
    val created = allReminders
        .filter { dayOf(it.createdAtUtc, zone) == date }
        .sortedBy { it.createdAtUtc }
    return DayAnalyticsDetail(date = date, completed = completed, created = created)
}
