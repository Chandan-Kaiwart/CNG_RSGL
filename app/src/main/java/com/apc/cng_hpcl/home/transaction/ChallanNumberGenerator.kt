package com.apc.cng_hpcl.home.transaction

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.*

class ChallanNumberGenerator(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("ChallanPrefs", Context.MODE_PRIVATE)
    private val dateFormat = SimpleDateFormat("yyyyMMdd", Locale.getDefault())

    companion object {
        private const val KEY_LAST_CHALLAN_DATE = "last_challan_date"
        private const val KEY_CHALLAN_COUNTER = "challan_counter"
        private const val CHALLAN_PREFIX = "CH"
    }

    /**
     * Generates a unique challan number in format: CH/YYYYMMDD/0001
     * Counter resets daily
     */
    fun generateChallanNumber(): String {
        val today = dateFormat.format(Date())
        val lastDate = prefs.getString(KEY_LAST_CHALLAN_DATE, "")

        val counter = if (lastDate == today) {
            // Same day - increment counter
            prefs.getInt(KEY_CHALLAN_COUNTER, 0) + 1
        } else {
            // New day - reset counter to 1
            1
        }

        // Save updated values
        prefs.edit().apply {
            putString(KEY_LAST_CHALLAN_DATE, today)
            putInt(KEY_CHALLAN_COUNTER, counter)
            apply()
        }

        // Format: CH/YYYYMMDD/0001
        val formattedCounter = String.format("%04d", counter)
        return "$CHALLAN_PREFIX/$today/$formattedCounter"
    }

    /**
     * Get the current counter value without incrementing
     */
    fun getCurrentCounter(): Int {
        return prefs.getInt(KEY_CHALLAN_COUNTER, 0)
    }

    /**
     * Reset counter (for testing purposes)
     */
    fun resetCounter() {
        prefs.edit().clear().apply()
    }
}