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
        private const val CHALLAN_PREFIX = "CH"
    }

    /**
     * Generates a unique challan number in format: CH-YYYYMMDD-XXXX
     * Where XXXX is a sequential number that resets daily
     */
    fun generateChallanNumber(): String {
        val currentDate = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        val lastDate = prefs.getString(KEY_LAST_CHALLAN_DATE, "")

        // Get the last sequence number
        val lastNumber = prefs.getInt(KEY_LAST_CHALLAN_NUMBER, 0)

        // Reset counter if it's a new day
        val sequenceNumber = if (currentDate == lastDate) {
            lastNumber + 1
        } else {
            1
        }

        // Save the new values
        prefs.edit().apply {
            putInt(KEY_LAST_CHALLAN_NUMBER, sequenceNumber)
            putString(KEY_LAST_CHALLAN_DATE, currentDate)
            apply()
        }

        // Format: CH-20240105-0001
        return String.format("%s-%s-%04d", CHALLAN_PREFIX, currentDate, sequenceNumber)
    }

    /**
     * Alternative format: Timestamp-based unique challan number
     * Format: CH-YYYYMMDDHHMMSS-XXX
     */
    fun generateTimestampBasedChallanNumber(): String {
        val timestamp = SimpleDateFormat("yyyyMMddHHmmss", Locale.getDefault()).format(Date())
        val random = (100..999).random()
        return "$CHALLAN_PREFIX-$timestamp-$random"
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
        val lastDate = prefs.getString(KEY_LAST_CHALLAN_DATE, "") ?: return null
        val lastNumber = prefs.getInt(KEY_LAST_CHALLAN_NUMBER, 0)

        if (lastDate.isEmpty() || lastNumber == 0) return null

        return String.format("%s-%s-%04d", CHALLAN_PREFIX, lastDate, lastNumber)
    }
}

