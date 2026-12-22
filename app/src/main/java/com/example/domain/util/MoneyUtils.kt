package com.example.domain.util

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

object MoneyUtils {
    private const val PAISA_PER_RUPEE = 100L

    fun rupeesToPaisa(rupeesText: String): Long? {
        val cleaned = rupeesText.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        val decimal = cleaned.toBigDecimalOrNull() ?: return null
        if (decimal < java.math.BigDecimal.ZERO) return null
        return decimal.multiply(java.math.BigDecimal(PAISA_PER_RUPEE)).toLong()
    }

    fun formatPkr(paisa: Long, showDecimals: Boolean = false): String {
        val isNegative = paisa < 0
        val absPaisa = kotlin.math.abs(paisa)
        val wholeRupees = absPaisa / PAISA_PER_RUPEE
        val remainderPaisa = absPaisa % PAISA_PER_RUPEE
        val formatter = NumberFormat.getIntegerInstance(Locale.US)
        val formattedWhole = formatter.format(wholeRupees)
        val prefix = if (isNegative) "-Rs. " else "Rs. "
        return if (showDecimals || remainderPaisa != 0L) {
            "$prefix$formattedWhole.${remainderPaisa.toString().padStart(2, '0')}"
        } else {
            "$prefix$formattedWhole"
        }
    }

    fun calculateTaxPaisa(taxableAmountPaisa: Long, taxRateBps: Int): Long {
        if (taxableAmountPaisa <= 0L || taxRateBps <= 0) return 0L
        return ((taxableAmountPaisa.toDouble() * taxRateBps.toDouble()) / 10_000.0).roundToLong()
    }

    fun formatStockDisplay(stockBaseUnits: Long, baseUnit: String, packUnit: String, multiplier: Int): String {
        if (packUnit.isBlank() || multiplier <= 1) {
            return "$stockBaseUnits $baseUnit"
        }
        val packs = stockBaseUnits / multiplier
        val rem = stockBaseUnits % multiplier
        return when {
            packs > 0L && rem > 0L -> "$packs $packUnit + $rem $baseUnit ($stockBaseUnits $baseUnit)"
            packs > 0L -> "$packs $packUnit ($stockBaseUnits $baseUnit)"
            else -> "$stockBaseUnits $baseUnit"
        }
    }
}
