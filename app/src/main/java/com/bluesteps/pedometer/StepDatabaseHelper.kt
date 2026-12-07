package com.bluesteps.pedometer

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

data class StreakInfo(val currentStreak: Int, val bestStreak: Int, val totalGoalsMet: Int)
data class RecordStats(val totalSteps: Long, val maxVal: Int, val maxDate: String?, val minVal: Int, val minDate: String?)

class StepDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "bluesteps.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE daily_steps (
                date TEXT PRIMARY KEY,
                steps INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun getStepsForDate(dateKey: String): Int {
        val cursor = readableDatabase.rawQuery(
            "SELECT steps FROM daily_steps WHERE date = ?",
            arrayOf(dateKey)
        )
        cursor.use {
            return if (it.moveToFirst()) it.getInt(0) else 0
        }
    }

    fun setStepsForDate(dateKey: String, steps: Int) {
        val cv = ContentValues().apply {
            put("date", dateKey)
            put("steps", steps.coerceAtLeast(0))
        }
        writableDatabase.insertWithOnConflict("daily_steps", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun addStepsForToday(delta: Int): Int {
        val today = StepUtils.todayKey()
        val current = getStepsForDate(today)
        val updated = (current + delta).coerceAtLeast(0)
        setStepsForDate(today, updated)
        return updated
    }

    fun getAllHistory(): LinkedHashMap<String, Int> {
        val map = LinkedHashMap<String, Int>()
        val cursor = readableDatabase.rawQuery(
            "SELECT date, steps FROM daily_steps WHERE steps > 0 ORDER BY date DESC",
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                map[it.getString(0)] = it.getInt(1)
            }
        }
        return map
    }

    fun getAvailableYears(): List<String> {
        val years = mutableListOf<String>()
        val cursor = readableDatabase.rawQuery(
            "SELECT DISTINCT substr(date, 1, 4) AS y FROM daily_steps WHERE steps > 0 ORDER BY y DESC",
            null
        )
        cursor.use {
            while (it.moveToNext()) years.add(it.getString(0))
        }
        return years
    }

    fun getSumInRange(startDate: LocalDate, endDate: LocalDate): Long {
        val cursor = readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(steps), 0) FROM daily_steps WHERE date >= ? AND date <= ?",
            arrayOf(StepUtils.formatKey(startDate), StepUtils.formatKey(endDate))
        )
        cursor.use {
            return if (it.moveToFirst()) it.getLong(0) else 0L
        }
    }

    fun calculateStreaks(goal: Int): StreakInfo {
        if (goal <= 0) return StreakInfo(0, 0, 0)
        val reached = HashSet<String>()
        val cursor = readableDatabase.rawQuery(
            "SELECT date FROM daily_steps WHERE steps >= ? ORDER BY date ASC",
            arrayOf(goal.toString())
        )
        val sortedDates = mutableListOf<LocalDate>()
        cursor.use {
            while (it.moveToNext()) {
                val key = it.getString(0)
                reached.add(key)
                sortedDates.add(StepUtils.parseDate(key))
            }
        }

        val today = LocalDate.now()
        var cursorDate = if (reached.contains(StepUtils.formatKey(today))) today else today.minusDays(1)
        var currentStreak = 0
        while (reached.contains(StepUtils.formatKey(cursorDate))) {
            currentStreak++
            cursorDate = cursorDate.minusDays(1)
        }

        var bestStreak = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in sortedDates) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            if (run > bestStreak) bestStreak = run
            prev = d
        }

        return StreakInfo(currentStreak, bestStreak, reached.size)
    }

    fun getAllTimeRecords(): RecordStats {
        var total = 0L
        var maxVal = 0
        var maxDate: String? = null
        var minVal = Int.MAX_VALUE
        var minDate: String? = null

        val cursor = readableDatabase.rawQuery(
            "SELECT date, steps FROM daily_steps WHERE steps > 0",
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                val d = it.getString(0)
                val s = it.getInt(1)
                total += s
                if (s > maxVal) { maxVal = s; maxDate = d }
                if (s < minVal) { minVal = s; minDate = d }
            }
        }
        if (minVal == Int.MAX_VALUE) minVal = 0
        return RecordStats(total, maxVal, maxDate, minVal, minDate)
    }
}
