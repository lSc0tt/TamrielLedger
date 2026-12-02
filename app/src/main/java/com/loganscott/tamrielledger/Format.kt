package com.loganscott.tamrielledger

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

object Format {
    private val unitFormat = DecimalFormat("#,##0.##")
    private val wholeFormat = DecimalFormat("#,##0")

    /** Per-unit price: keeps up to two decimals (e.g. 12.62), drops them for big prices. */
    fun unit(v: Double): String = if (v >= 1000) wholeFormat.format(v.roundToLong()) else unitFormat.format(v)

    /** Totals are whole gold, like in-game. */
    fun total(v: Double): String = wholeFormat.format(v.roundToLong())

    fun quantity(q: Long): String = wholeFormat.format(q)

    /** Axis-style gold: 950, 12K, 1.2M. */
    fun compact(v: Double): String = when {
        v >= 1_000_000 -> DecimalFormat("#,##0.#").format(v / 1_000_000) + "M"
        v >= 10_000 -> wholeFormat.format(v / 1_000) + "K"
        v >= 1_000 -> DecimalFormat("#,##0.#").format(v / 1_000) + "K"
        v >= 100 -> wholeFormat.format(v)
        else -> unitFormat.format(v)
    }

    /**
     * Lenient gold/quantity parsing: "1,250", "12.5", "15k", "1.2m". Returns null if unparseable or negative.
     */
    fun parseAmount(input: String): Double? {
        var s = input.trim().lowercase(Locale.ROOT).replace(",", "").replace(" ", "").removeSuffix("g")
        var mult = 1.0
        when {
            s.endsWith("k") -> { mult = 1_000.0; s = s.dropLast(1) }
            s.endsWith("m") -> { mult = 1_000_000.0; s = s.dropLast(1) }
        }
        val v = s.toDoubleOrNull() ?: return null
        return (v * mult).takeIf { it >= 0 && it.isFinite() }
    }

    fun parseQuantity(input: String): Long? =
        parseAmount(input)?.takeIf { it <= MAX_QUANTITY }?.roundToLong()

    const val MAX_QUANTITY = 99_999_999L

    fun ago(at: Long, now: Long = System.currentTimeMillis()): String {
        val mins = (now - at) / 60_000
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "$mins min ago"
            mins < 60 * 24 -> "${mins / 60} h ago"
            mins < 60 * 24 * 7 -> "${mins / (60 * 24)} d ago"
            else -> date(at)
        }
    }

    fun date(at: Long): String = SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(at))
    fun dateTime(at: Long): String = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(at))
}
