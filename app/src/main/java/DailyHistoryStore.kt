package com.example.notitime

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

data class DailyRecord(
    val date: LocalDate,
    val totalMinutes: Long,
    val reminderCount: Int,
    val intervals: List<UsageInterval>
)

object DailyHistoryStore {

    private const val DIR_NAME = "daily_history"
    private const val MAX_DAYS_KEPT = 365
    private val lock = Any()

    private fun historyDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    private fun dayFile(dir: File, date: LocalDate): File =
        File(dir, "$date.json")

    fun saveDay(context: Context, record: DailyRecord) {
        synchronized(lock) {
            val dir = historyDir(context)
            val target = dayFile(dir, record.date)
            val isNewDay = !target.exists()
            val existing = if (!isNewDay) readFile(target) else null

            val existingTotal = existing?.totalMinutes ?: 0L
            val existingReminders = existing?.reminderCount ?: 0
            val existingIntervals = existing?.intervals.orEmpty()

            val incomingTotal = record.totalMinutes.coerceAtLeast(0L)
            val incomingReminders = record.reminderCount.coerceAtLeast(0)

            val mergedTotal = maxOf(existingTotal, incomingTotal)
            val mergedReminders = maxOf(existingReminders, incomingReminders)

            val incomingMaxEnd = record.intervals.maxOfOrNull { it.endMinuteOfDay } ?: 0f
            val existingMaxEnd = existingIntervals.maxOfOrNull { it.endMinuteOfDay } ?: 0f
            val incomingSum = record.intervals.sumOf { (it.endMinuteOfDay - it.startMinuteOfDay).toDouble() }
            val existingSum = existingIntervals.sumOf { (it.endMinuteOfDay - it.startMinuteOfDay).toDouble() }

            val useNewIntervals = existing == null || (
                    record.intervals.isNotEmpty() && (
                            incomingTotal > existingTotal ||
                                    (incomingTotal == existingTotal &&
                                            incomingMaxEnd >= existingMaxEnd &&
                                            incomingSum >= existingSum)
                            )
                    )
            val mergedIntervals = if (useNewIntervals) record.intervals else existingIntervals

            val intervalsMeaningfullyChanged = useNewIntervals && (
                    mergedIntervals.size != existingIntervals.size ||
                            (incomingMaxEnd - existingMaxEnd) >= 0.25f ||
                            (incomingSum - existingSum) >= 0.25
                    )
            val changed = existing == null ||
                    mergedTotal != existingTotal ||
                    mergedReminders != existingReminders ||
                    intervalsMeaningfullyChanged
            if (!changed) return

            val arr = JSONArray()
            mergedIntervals.forEach { iv ->
                arr.put(
                    JSONObject()
                        .put("s", iv.startMinuteOfDay.coerceIn(0f, 1440f).toDouble())
                        .put("e", iv.endMinuteOfDay.coerceIn(0f, 1440f).toDouble())
                )
            }

            val json = JSONObject()
                .put("date", record.date.toString())
                .put("totalMinutes", mergedTotal)
                .put("reminderCount", mergedReminders)
                .put("intervals", arr)

            val tmp = File(dir, "${record.date}.json.tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(target)) {
                target.writeText(json.toString())
                tmp.delete()
            }

            if (isNewDay) pruneOldDays(dir)
        }
    }

    fun loadDay(context: Context, date: LocalDate): DailyRecord? =
        synchronized(lock) {
            val file = dayFile(historyDir(context), date)
            if (file.exists()) readFile(file) else null
        }

    fun getAvailableDates(context: Context): List<LocalDate> =
        synchronized(lock) {
            historyDir(context)
                .listFiles { f -> f.isFile && f.extension == "json" }
                ?.mapNotNull { runCatching { LocalDate.parse(it.nameWithoutExtension) }.getOrNull() }
                ?.sortedDescending()
                ?: emptyList()
        }

    private fun readFile(file: File): DailyRecord? =
        runCatching {
            val json = JSONObject(file.readText())
            val date = LocalDate.parse(json.getString("date"))
            val totalMinutes = json.optLong("totalMinutes", 0L).coerceAtLeast(0L)
            val reminderCount = json.optInt("reminderCount", 0).coerceAtLeast(0)
            val arr = json.optJSONArray("intervals") ?: JSONArray()
            val intervals = ArrayList<UsageInterval>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val start = obj.optDouble("s", 0.0).toFloat().coerceIn(0f, 1440f)
                val end = obj.optDouble("e", 0.0).toFloat().coerceIn(0f, 1440f)
                if (end >= start) intervals.add(UsageInterval(start, end))
            }
            DailyRecord(date, totalMinutes, reminderCount, intervals)
        }.getOrNull()

    private fun pruneOldDays(dir: File) {
        val cutoff = LocalDate.now().minusDays(MAX_DAYS_KEPT.toLong())
        dir.listFiles { f -> f.isFile && f.extension == "json" }?.forEach { file ->
            val date = runCatching { LocalDate.parse(file.nameWithoutExtension) }.getOrNull()
            if (date != null && date.isBefore(cutoff)) file.delete()
        }
    }
}