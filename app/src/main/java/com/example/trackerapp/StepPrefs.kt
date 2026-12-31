package com.example.trackerapp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DailyRecord(val date: String, val steps: Long)

/**
 * Persists daily step baselines, 7-day history, and independent Start/Stop trip state.
 */
class StepPrefs(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentDate(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /**
     * Updates today's step count and (if active) the trip counter from the hardware
     * cumulative steps-since-boot value. Rolls over previous days into 7-day history.
     */
    fun recordTotalSinceBoot(totalSinceBoot: Long): Long {
        val today = currentDate()
        val savedDate = prefs.getString(KEY_BASELINE_DATE, null)
        var baseline = prefs.getLong(KEY_BASELINE_STEPS, -1L)
        var carryOver = prefs.getLong(KEY_CARRY_OVER_STEPS, 0L)
        val prevTodaySteps = prefs.getLong(KEY_TODAY_STEPS, 0L)

        if (savedDate != null && savedDate != today) {
            saveDayToHistory(savedDate, prevTodaySteps)
            baseline = totalSinceBoot
            carryOver = 0L
            prefs.edit()
                .putString(KEY_BASELINE_DATE, today)
                .putLong(KEY_BASELINE_STEPS, baseline)
                .putLong(KEY_CARRY_OVER_STEPS, 0L)
                .apply()
        } else if (savedDate == null || baseline < 0L) {
            baseline = totalSinceBoot
            carryOver = 0L
            prefs.edit()
                .putString(KEY_BASELINE_DATE, today)
                .putLong(KEY_BASELINE_STEPS, baseline)
                .putLong(KEY_CARRY_OVER_STEPS, 0L)
                .apply()
        } else if (totalSinceBoot < baseline) {
            // Device rebooted mid-day: preserve steps already counted today.
            carryOver = prevTodaySteps
            baseline = totalSinceBoot
            prefs.edit()
                .putLong(KEY_BASELINE_STEPS, baseline)
                .putLong(KEY_CARRY_OVER_STEPS, carryOver)
                .apply()
        }

        val todaySteps = carryOver + (totalSinceBoot - baseline).coerceAtLeast(0L)
        prefs.edit()
            .putLong(KEY_LAST_BOOT_TOTAL, totalSinceBoot)
            .putLong(KEY_TODAY_STEPS, todaySteps)
            .apply()

        if (isTripActive()) {
            updateActiveTrip(totalSinceBoot)
        }

        return todaySteps
    }

    /**
     * Checks if the calendar date changed since the app was last used,
     * archiving yesterday's steps even before a new sensor event arrives.
     */
    fun getTodaySteps(): Long {
        val today = currentDate()
        val savedDate = prefs.getString(KEY_BASELINE_DATE, null)
        if (savedDate != null && savedDate != today) {
            val prevSteps = prefs.getLong(KEY_TODAY_STEPS, 0L)
            saveDayToHistory(savedDate, prevSteps)
            prefs.edit()
                .putString(KEY_BASELINE_DATE, today)
                .putLong(KEY_BASELINE_STEPS, -1L)
                .putLong(KEY_CARRY_OVER_STEPS, 0L)
                .putLong(KEY_TODAY_STEPS, 0L)
                .apply()
            return 0L
        }
        return prefs.getLong(KEY_TODAY_STEPS, 0L)
    }

    fun isTripActive(): Boolean = prefs.getBoolean(KEY_TRIP_ACTIVE, false)

    fun hasCompletedTrip(): Boolean = prefs.getBoolean(KEY_TRIP_HAS_RESULT, false)

    fun getTripSteps(): Long = prefs.getLong(KEY_TRIP_STEPS, 0L)

    fun startTrip() {
        val lastBoot = prefs.getLong(KEY_LAST_BOOT_TOTAL, -1L)
        prefs.edit()
            .putBoolean(KEY_TRIP_ACTIVE, true)
            .putBoolean(KEY_TRIP_HAS_RESULT, false)
            .putLong(KEY_TRIP_START_BOOT, lastBoot)
            .putLong(KEY_TRIP_CARRY_OVER, 0L)
            .putLong(KEY_TRIP_STEPS, 0L)
            .apply()
    }

    fun stopTrip() {
        prefs.edit()
            .putBoolean(KEY_TRIP_ACTIVE, false)
            .putBoolean(KEY_TRIP_HAS_RESULT, true)
            .apply()
    }

    private fun updateActiveTrip(totalSinceBoot: Long) {
        var tripStart = prefs.getLong(KEY_TRIP_START_BOOT, -1L)
        var tripCarry = prefs.getLong(KEY_TRIP_CARRY_OVER, 0L)
        val prevTripSteps = prefs.getLong(KEY_TRIP_STEPS, 0L)

        if (tripStart < 0L) {
            tripStart = totalSinceBoot
            prefs.edit().putLong(KEY_TRIP_START_BOOT, tripStart).apply()
        } else if (totalSinceBoot < tripStart) {
            // Device rebooted during an active trip.
            tripCarry = prevTripSteps
            tripStart = totalSinceBoot
            prefs.edit()
                .putLong(KEY_TRIP_START_BOOT, tripStart)
                .putLong(KEY_TRIP_CARRY_OVER, tripCarry)
                .apply()
        }

        val tripSteps = tripCarry + (totalSinceBoot - tripStart).coerceAtLeast(0L)
        prefs.edit().putLong(KEY_TRIP_STEPS, tripSteps).apply()
    }

    private fun saveDayToHistory(date: String, steps: Long) {
        val list = getHistory().filter { it.date != date }.toMutableList()
        list.add(0, DailyRecord(date, steps))
        val trimmed = list.sortedByDescending { it.date }.take(MAX_HISTORY_DAYS)

        val jsonArray = JSONArray()
        for (item in trimmed) {
            val obj = JSONObject()
            obj.put("date", item.date)
            obj.put("steps", item.steps)
            jsonArray.put(obj)
        }
        prefs.edit().putString(KEY_HISTORY_JSON, jsonArray.toString()).apply()
    }

    fun getHistory(): List<DailyRecord> {
        val raw = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val result = mutableListOf<DailyRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                result.add(DailyRecord(obj.getString("date"), obj.getLong("steps")))
            }
            result.sortedByDescending { it.date }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getHeightFeet(): Int = prefs.getInt(KEY_HEIGHT_FEET, DEFAULT_HEIGHT_FEET)

    fun getHeightInches(): Int = prefs.getInt(KEY_HEIGHT_INCHES, DEFAULT_HEIGHT_INCHES)

    fun setHeight(feet: Int, inches: Int) {
        prefs.edit()
            .putInt(KEY_HEIGHT_FEET, feet)
            .putInt(KEY_HEIGHT_INCHES, inches)
            .apply()
    }

    /**
     * Computes walking step length in meters from height (height_cm * 0.414 / 100).
     * Default 5'6" (167.64 cm) gives ~0.694 m per step.
     */
    fun getStrideMeters(): Double {
        val totalInches = (getHeightFeet() * 12) + getHeightInches()
        val heightCm = totalInches * 2.54
        return (heightCm * STRIDE_HEIGHT_FACTOR) / 100.0
    }

    companion object {
        private const val PREFS_NAME = "tracker_app_prefs"
        private const val KEY_BASELINE_DATE = "baseline_date"
        private const val KEY_BASELINE_STEPS = "baseline_steps"
        private const val KEY_CARRY_OVER_STEPS = "carry_over_steps"
        private const val KEY_LAST_BOOT_TOTAL = "last_boot_total"
        private const val KEY_TODAY_STEPS = "today_steps"

        private const val KEY_TRIP_ACTIVE = "trip_active"
        private const val KEY_TRIP_HAS_RESULT = "trip_has_result"
        private const val KEY_TRIP_START_BOOT = "trip_start_boot"
        private const val KEY_TRIP_CARRY_OVER = "trip_carry_over"
        private const val KEY_TRIP_STEPS = "trip_steps"

        private const val KEY_HISTORY_JSON = "history_json"
        private const val MAX_HISTORY_DAYS = 7

        private const val KEY_HEIGHT_FEET = "height_feet"
        private const val KEY_HEIGHT_INCHES = "height_inches"
        private const val DEFAULT_HEIGHT_FEET = 5
        private const val DEFAULT_HEIGHT_INCHES = 6
        private const val STRIDE_HEIGHT_FACTOR = 0.414
    }
}
