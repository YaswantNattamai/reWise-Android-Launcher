package com.rewised.launcher.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object Day {
    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun dateTime(millis: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)

    /** Before the "day starts" hour, it still counts as yesterday. */
    fun logicalToday(millis: Long, startHour: Int): LocalDate {
        val dt = dateTime(millis)
        return if (dt.hour < startHour) dt.toLocalDate().minusDays(1) else dt.toLocalDate()
    }

    fun startMillis(date: LocalDate, startHour: Int): Long =
        date.atTime(startHour, 0).atZone(zone).toInstant().toEpochMilli()

    val long: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())
    val short: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
    val withYear: DateTimeFormatter get() = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
}

object TaskParser {
    data class Parsed(val text: String, val time: String?)

    private val ampm = Regex("""(?i)(?:^|\s)(?:at\s+|@\s*)?(\d{1,2})(?:[:.](\d{2}))?\s*(am|pm)\b""")
    private val h24 = Regex("""(?i)(?:^|\s)(?:at\s+|@\s*)?([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val spaces = Regex("""\s+""")

    fun parse(input: String): Parsed {
        ampm.find(input)?.let { m ->
            var h = m.groupValues[1].toInt()
            val min = m.groupValues[2].ifEmpty { "0" }.toInt()
            if (h in 1..12 && min in 0..59) {
                if (h == 12) h = 0
                if (m.groupValues[3].equals("pm", true)) h += 12
                return Parsed(clean(input.removeRange(m.range)), hhmm(h, min))
            }
        }
        h24.find(input)?.let { m ->
            return Parsed(clean(input.removeRange(m.range)), hhmm(m.groupValues[1].toInt(), m.groupValues[2].toInt()))
        }
        return Parsed(input.trim(), null)
    }

    private fun clean(s: String) = s.replace(spaces, " ").trim()
    private fun hhmm(h: Int, m: Int) = String.format(Locale.ROOT, "%02d:%02d", h, m)

    /** "19:30" -> "7:30 pm" */
    fun display(time: String): String {
        val (h, m) = time.split(":").map { it.toInt() }
        val h12 = if (h % 12 == 0) 12 else h % 12
        val suffix = if (h < 12) "am" else "pm"
        return if (m == 0) "$h12 $suffix" else String.format(Locale.ROOT, "%d:%02d %s", h12, m, suffix)
    }
}

object Fmt {
    fun duration(ms: Long): String {
        val totalMin = (ms / 60_000).toInt()
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h == 0 -> "${m}m"
            m == 0 -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    fun hours(v: Float): String {
        val totalMin = (v * 60).roundToInt()
        val h = totalMin / 60
        val m = totalMin % 60
        return if (m == 0) "${h}h" else "${h}h ${m}m"
    }

    /** Reads "6:45", "6.5", "6,5", "6h 45m", "6h", "45m" as hours. Null if it can't. */
    fun parseHours(input: String): Float? {
        val s = input.trim().lowercase().replace(',', '.')
        if (s.isEmpty()) return null
        Regex("""^(\d{1,2}):(\d{1,2})$""").find(s)?.let { m ->
            val (h, mm) = m.destructured
            return (h.toInt() + mm.toInt() / 60f).takeIf { mm.toInt() < 60 && it <= 24f }
        }
        Regex("""^(?:(\d{1,2}(?:\.\d+)?)\s*h(?:ours?|rs?)?)?\s*(?:(\d{1,3})\s*m(?:in(?:utes?)?)?)?$""").find(s)?.let { m ->
            val (h, mm) = m.destructured
            if (h.isNotEmpty() || mm.isNotEmpty()) {
                return ((h.toFloatOrNull() ?: 0f) + (mm.toIntOrNull() ?: 0) / 60f).takeIf { it in 0f..24f }
            }
        }
        return s.toFloatOrNull()?.takeIf { it in 0f..24f }
    }

    /** "Today, 3:42 pm", "Yesterday, 21:10", "Fri 12 Dec, 3:42 pm", "12 Dec 2025, 3:42 pm". */
    fun stamp(millis: Long, is24h: Boolean): String {
        val dt = Day.dateTime(millis)
        val time = dt.format(DateTimeFormatter.ofPattern(if (is24h) "HH:mm" else "h:mm a", Locale.getDefault()))
            .replace("AM", "am").replace("PM", "pm")
        val today = java.time.LocalDate.now()
        val d = dt.toLocalDate()
        val day = when {
            d == today -> "Today"
            d == today.minusDays(1) -> "Yesterday"
            d.year == today.year -> d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
            else -> d.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
        }
        return "$day, $time"
    }

    fun number(v: Float): String =
        if (abs(v - v.roundToInt()) < 0.05f) v.roundToInt().toString() else String.format(Locale.getDefault(), "%.1f", v)

    fun value(h: Habit, v: Float): String = when (h.kind) {
        HabitKind.SLEEP -> hours(v)
        else -> if (h.unit.isBlank()) number(v) else "${number(v)} ${h.unit}"
    }
}

/* ---------- habits ---------- */

fun AppData.valuesFor(habitId: Long): Map<String, HabitLog> =
    logs.filter { it.habitId == habitId }.associateBy { it.date }

object HabitStats {
    fun lastDays(today: LocalDate, n: Int): List<LocalDate> = (n - 1 downTo 0).map { today.minusDays(it.toLong()) }

    /** Never miss twice: only two quiet days in a row get a (gentle) note. */
    fun missedTwice(h: Habit, logs: Map<String, HabitLog>, today: LocalDate): Boolean {
        val y = today.minusDays(1)
        val yy = today.minusDays(2)
        val created = LocalDate.parse(h.created)
        return !created.isAfter(yy) && y.toString() !in logs && yy.toString() !in logs && today.toString() !in logs
    }

    fun consistency(logs: Map<String, HabitLog>, today: LocalDate, days: Int): Int =
        lastDays(today, days).count { it.toString() in logs }

    /** ~66 days, mostly consistent (Lally et al. 2009). */
    fun readyToGraduate(h: Habit, logs: Map<String, HabitLog>, today: LocalDate): Boolean {
        val age = ChronoUnit.DAYS.between(LocalDate.parse(h.created), today)
        return !h.graduated && age >= 66 && consistency(logs, today, 66) >= 53
    }

    fun typicalSleep(h: Habit, logs: Map<String, HabitLog>): Float =
        logs.values.maxByOrNull { it.date }?.value ?: h.goal.takeIf { it > 0 } ?: 7f

    private fun avg(values: List<Float>): Float? = if (values.isEmpty()) null else values.average().toFloat()

    fun weekSummary(h: Habit, logs: Map<String, HabitLog>, today: LocalDate): String {
        val thisWeek = avg(lastDays(today, 7).mapNotNull { logs[it.toString()]?.value })
        val lastWeek = avg(lastDays(today.minusDays(7), 7).mapNotNull { logs[it.toString()]?.value })
            ?: return thisWeek?.let { "Averaged ${Fmt.value(h, it)} this week." } ?: "Nothing logged this week yet."
        if (thisWeek == null) return "Nothing logged this week yet. Last week averaged ${Fmt.value(h, lastWeek)}."
        val diff = thisWeek - lastWeek
        val tolerance = if (h.kind == HabitKind.SLEEP) 5f / 60f else 0.1f
        return if (abs(diff) < tolerance) {
            "Averaged ${Fmt.value(h, thisWeek)} this week, about the same as last week."
        } else {
            val amount = if (h.kind == HabitKind.SLEEP) Fmt.hours(abs(diff)).removePrefix("0h ") else Fmt.value(h, abs(diff))
            "Averaged ${Fmt.value(h, thisWeek)} this week, $amount ${if (diff > 0) "more" else "less"} than last week."
        }
    }
}

object Dates {
    /**
     * The next time this date comes round, today included: this year's or next year's for
     * repeating dates (29 Feb falls on 28 Feb in other years), the date itself for one-time ones.
     */
    fun next(d: ImportantDate, today: java.time.LocalDate): java.time.LocalDate {
        fun on(year: Int): java.time.LocalDate {
            val ym = java.time.YearMonth.of(year, d.month)
            return ym.atDay(d.day.coerceAtMost(ym.lengthOfMonth()))
        }
        if (!d.repeats) return on(d.year ?: today.year)
        val thisYear = on(today.year)
        return if (thisYear.isBefore(today)) on(today.year + 1) else thisYear
    }

    /** Days until the date; negative once a one-time date has passed. */
    fun daysUntil(d: ImportantDate, today: java.time.LocalDate): Long =
        java.time.temporal.ChronoUnit.DAYS.between(today, next(d, today))

    fun whenText(days: Long): String = when {
        days == 0L -> "Today"
        days == 1L -> "Tomorrow"
        days == -1L -> "Yesterday"
        days < 0 -> "${-days} days ago"
        else -> "in $days days"
    }

    /** "turns 30" / "30th anniversary", when the year is known. Only for repeating dates. */
    fun milestone(d: ImportantDate, today: java.time.LocalDate): String? {
        if (!d.repeats) return null
        val y = d.year ?: return null
        val n = next(d, today).year - y
        if (n <= 0) return null
        return when (d.kind) {
            DateKind.BIRTHDAY -> "turns $n"
            DateKind.ANNIVERSARY -> "${ordinal(n)} anniversary"
            DateKind.DEADLINE, DateKind.OTHER -> "$n ${if (n == 1) "year" else "years"}"
        }
    }

    fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
        return "$n$suffix"
    }

    fun kindLabel(k: DateKind) = when (k) {
        DateKind.BIRTHDAY -> "Birthday"
        DateKind.ANNIVERSARY -> "Anniversary"
        DateKind.DEADLINE -> "Deadline"
        DateKind.OTHER -> "Date"
    }

    /** "12 March" or "12 March 1995". */
    fun dayText(d: ImportantDate): String {
        val m = java.time.Month.of(d.month).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
        return "${d.day} $m" + (d.year?.let { " $it" } ?: "")
    }

    /** The date as shown in lists: "12 March" for repeating dates, "Fri, 9 Jan 2027" for one-time ones. */
    fun shortText(d: ImportantDate, today: java.time.LocalDate): String =
        if (d.repeats) dayText(d.copy(year = null))
        else next(d, today).format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM yyyy", java.util.Locale.getDefault()))

    /** Notification title: "Due tomorrow: Thesis draft", "Today: Mom". */
    fun reminderTitle(d: ImportantDate, days: Long): String = when {
        d.kind == DateKind.DEADLINE -> (if (days == 0L) "Due today: " else "Due tomorrow: ") + d.name
        else -> (if (days == 0L) "Today: " else "Tomorrow: ") + d.name
    }
}

object Streaks {
    /** Whole days since the streak started (0 on the first day). */
    fun current(t: Tracker, today: java.time.LocalDate): Int =
        runCatching { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(t.since), today).toInt() }
            .getOrDefault(0).coerceAtLeast(0)

    fun best(t: Tracker, today: java.time.LocalDate): Int = maxOf(t.best, current(t, today))

    fun daysText(n: Int): String = if (n == 1) "1 day" else "$n days"

    /** A friendlier name for round numbers: "1 week", "3 months", "1 year". */
    fun milestone(n: Int): String? = when {
        n >= 365 && n % 365 == 0 -> (n / 365).let { if (it == 1) "1 year" else "$it years" }
        n >= 30 && n % 30 == 0 && n < 365 -> (n / 30).let { if (it == 1) "1 month" else "$it months" }
        n >= 7 && n % 7 == 0 && n < 30 -> (n / 7).let { if (it == 1) "1 week" else "$it weeks" }
        else -> null
    }
}

/** Tags are stored lowercase, without the #. */
fun cleanTag(raw: String): String = raw.trim().trimStart('#').trim().lowercase().replace(Regex("\\s+"), "-")
