package com.fitlog.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 日期工具：全部使用本地日期，避免 UTC 导致的跨日错位。 */
object Dates {

    val ISO: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun today(): LocalDate = LocalDate.now()

    fun format(date: LocalDate): String = date.format(ISO)

    fun parse(value: String): LocalDate = LocalDate.parse(value, ISO)

    /** 周一 = 1 … 周日 = 7，与 plan_days.dayOfWeek 一致。 */
    fun dayIndex(date: LocalDate): Int = date.dayOfWeek.value

    fun weekStart(date: LocalDate, mondayFirst: Boolean = true): LocalDate =
        if (mondayFirst) date.with(DayOfWeek.MONDAY) else date.with(DayOfWeek.SUNDAY)

    fun weekRange(date: LocalDate, mondayFirst: Boolean = true): Pair<String, String> {
        val start = weekStart(date, mondayFirst)
        return format(start) to format(start.plusDays(6))
    }

    fun monthRange(date: LocalDate): Pair<String, String> {
        val start = date.withDayOfMonth(1)
        return format(start) to format(start.plusMonths(1).minusDays(1))
    }

    /** 2026-12-13 → 12月13日 周六 */
    fun humanDate(value: String): String = runCatching {
        val d = parse(value)
        val names = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        "${d.monthValue}月${d.dayOfMonth}日 ${names[d.dayOfWeek.value - 1]}"
    }.getOrDefault(value)

    fun weekDayName(dayOfWeek: Int): String =
        listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
            .getOrElse(dayOfWeek - 1) { "" }

    fun humanDuration(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        return when {
            h > 0 && m > 0 -> "${h}小时${m}分"
            h > 0 -> "${h}小时"
            else -> "${m}分钟"
        }
    }
}
