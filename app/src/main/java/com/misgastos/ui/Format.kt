package com.misgastos.ui

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

val CO: Locale = Locale("es", "CO")
private val nf = NumberFormat.getIntegerInstance(CO)

fun money(v: Long): String = (if (v < 0) "-$" else "$") + nf.format(abs(v))

fun number(v: Long): String = nf.format(v)

/** 215290 -> "215K", 1240000 -> "1,2M" */
fun compact(v: Long): String {
    val a = abs(v)
    val s = when {
        a >= 1_000_000 -> String.format(CO, "%.1fM", a / 1_000_000.0).replace(",0M", "M")
        a >= 1_000 -> "${(a / 1000.0).roundToLong()}K"
        else -> a.toString()
    }
    return (if (v < 0) "-" else "") + s
}

fun percent(ratio: Float): String = String.format(CO, "%.1f%%", ratio * 100)

private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", CO)
private val dayFmt = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", CO)
private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", CO)
private val timeFmt = DateTimeFormatter.ofPattern("d MMM, HH:mm", CO)

fun monthLabel(m: YearMonth): String = m.format(monthFmt).replaceFirstChar { it.uppercase() }
fun dayLabel(d: LocalDate): String = d.format(dayFmt).replaceFirstChar { it.uppercase() }
fun dateLabel(ts: Long): String = localDate(ts).format(dateFmt)
fun timeLabel(ts: Long): String = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).format(timeFmt)
fun localDate(ts: Long): LocalDate = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()

/** Solo dígitos (y opcionalmente un signo menos al inicio). */
fun digitsOnly(s: String, allowNegative: Boolean = false): String {
    val neg = allowNegative && s.trimStart().startsWith("-")
    return (if (neg) "-" else "") + s.filter { it.isDigit() }.take(13)
}
