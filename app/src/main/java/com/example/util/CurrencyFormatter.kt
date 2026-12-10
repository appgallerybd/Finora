package com.example.util

import com.example.data.local.SupportedCurrency
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object CurrencyFormatter {
    fun format(amount: Double, currencyCode: String, showPlusSign: Boolean = false): String {
        val currency = SupportedCurrency.fromCode(currencyCode)
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = currency.decimals
            maximumFractionDigits = currency.decimals
            isGroupingUsed = true
        }
        val sign = when {
            amount < 0 -> "-"
            showPlusSign && amount > 0 -> "+"
            else -> ""
        }
        return "$sign${currency.symbol}${nf.format(abs(amount))}"
    }

    fun formatCompact(amount: Double, currencyCode: String): String {
        val currency = SupportedCurrency.fromCode(currencyCode)
        val absVal = abs(amount)
        val sign = if (amount < 0) "-" else ""
        return when {
            absVal >= 1_000_000 -> "$sign${currency.symbol}${String.format(Locale.US, "%.1fM", absVal / 1_000_000)}"
            absVal >= 1_000 -> "$sign${currency.symbol}${String.format(Locale.US, "%.1fK", absVal / 1_000)}"
            else -> format(amount, currencyCode)
        }
    }
}

object DateUtils {
    fun formatDate(epochMillis: Long): String =
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(epochMillis))

    fun formatShortDate(epochMillis: Long): String =
        SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(epochMillis))

    fun formatDateTime(epochMillis: Long): String =
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(epochMillis))

    fun formatMonthYear(epochMillis: Long): String =
        SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(epochMillis))

    fun startOfToday(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfToday(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    fun startOfWeek(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfWeek(): Long = startOfWeek() + 7L * 24 * 60 * 60 * 1000 - 1

    fun startOfMonth(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfMonth(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    fun startOfYear(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.MONTH, Calendar.JANUARY)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfYear(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.MONTH, Calendar.DECEMBER)
        cal.set(Calendar.DAY_OF_MONTH, 31)
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }
}
