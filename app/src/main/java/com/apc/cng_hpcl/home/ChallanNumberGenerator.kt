package com.apc.cng_hpcl.home

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.*

class ChallanNumberGenerator(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        "ChallanPrefs",
        Context.MODE_PRIVATE
    )

    companion object {
        private const val KEY_LAST_CHALLAN_NUMBER = "last_challan_number"
        private const val KEY_LAST_CHALLAN_DATE = "last_challan_date"
        private const val CHALLAN_PREFIX = "RSGL/KOTA"
    }

    /**
     * Generates a unique challan number in format: RSGL/KOTA/25-26/XXXXXXXX
     * Where XXXXXXXX is a sequential 8-digit number that resets yearly
     */
    fun generateChallanNumber(): String {
        val calendar = Calendar.getInstance()
        val currentYear = calendar.get(Calendar.YEAR)
        val currentMonth = calendar.get(Calendar.MONTH) + 1 // 0-indexed

        // Determine financial year (April to March)
        val financialYear = if (currentMonth >= 4) {
            "${currentYear.toString().substring(2)}-${(currentYear + 1).toString().substring(2)}"
        } else {
            "${(currentYear - 1).toString().substring(2)}-${currentYear.toString().substring(2)}"
        }

        val lastFinancialYear = prefs.getString(KEY_LAST_CHALLAN_DATE, "")

        // Get the last sequence number
        val lastNumber = prefs.getInt(KEY_LAST_CHALLAN_NUMBER, 0)

        // Reset counter if it's a new financial year
        val sequenceNumber = if (financialYear == lastFinancialYear) {
            lastNumber + 1
        } else {
            1
        }

        // Save the new values
        prefs.edit().apply {
            putInt(KEY_LAST_CHALLAN_NUMBER, sequenceNumber)
            putString(KEY_LAST_CHALLAN_DATE, financialYear)
            apply()
        }

        // Format: RSGL/KOTA/25-26/00000001
        return String.format("%s/%s/%08d", CHALLAN_PREFIX, financialYear, sequenceNumber)
    }

    /**
     * Alternative: Generate with random 8-digit number (like shown in your screenshot)
     * Format: RSGL/KOTA/25-26/XXXXXXXX
     */
    fun generateRandomChallanNumber(): String {
        val calendar = Calendar.getInstance()
        val currentYear = calendar.get(Calendar.YEAR)
        val currentMonth = calendar.get(Calendar.MONTH) + 1

        val financialYear = if (currentMonth >= 4) {
            "${currentYear.toString().substring(2)}-${(currentYear + 1).toString().substring(2)}"
        } else {
            "${(currentYear - 1).toString().substring(2)}-${currentYear.toString().substring(2)}"
        }

        // Generate random 8-digit number
        val randomNumber = (10000000..99999999).random()

        return String.format("%s/%s/%08d", CHALLAN_PREFIX, financialYear, randomNumber)
    }

    /**
     * Reset the challan counter (use with caution)
     */
    fun resetCounter() {
        prefs.edit().clear().apply()
    }

    /**
     * Get the last generated challan number
     */
    fun getLastChallanNumber(): String? {
        val lastFinancialYear = prefs.getString(KEY_LAST_CHALLAN_DATE, "") ?: return null
        val lastNumber = prefs.getInt(KEY_LAST_CHALLAN_NUMBER, 0)

        if (lastFinancialYear.isEmpty() || lastNumber == 0) return null

        return String.format("%s/%s/%08d", CHALLAN_PREFIX, lastFinancialYear, lastNumber)
    }
}