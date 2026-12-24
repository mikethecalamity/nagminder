package com.nagminder.app

import java.io.File
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Serialize, load and save the tasks and completions */
object Store {
    private const val DATA_FILE = "data.json"
    private const val COMPLETION_DAYS_KEPT = 90L

    /**
     * Convert the data to JSON
     *
     * @param data the [AppData] to convert
     * @return the JSON text
     */
    fun toJson(data: AppData): String = JSONObject().apply {
        put("version", 1)
        put("tasks", JSONArray(data.tasks.map { task ->
            JSONObject().apply {
                put("id", task.id)
                put("name", task.name)
                put("notes", task.notes ?: JSONObject.NULL)
                put("days", JSONArray(task.days.sorted().map(DayOfWeek::name)))
                put("time", task.time.toString())
                put("alertStyle", task.alertStyle.name)
                put("nag", task.nag)
                putWindow(task.window)
                put("groupId", task.groupId ?: JSONObject.NULL)
                put("enabled", task.enabled)
                put("createdAt", task.createdAt.toString())
            }
        }))
        put("completions", JSONArray(data.completions.map { completion ->
            JSONObject().apply {
                put("taskId", completion.taskId)
                put("date", completion.date.toString())
                put("completedAt", completion.completedAt.toString())
            }
        }))
        put("groups", JSONArray(data.groups.map { group ->
            JSONObject().apply {
                put("id", group.id)
                put("name", group.name)
                putWindow(group.window)
            }
        }))
    }.toString()

    /**
     * Read data from JSON
     *
     * @param text the JSON text
     * @return the data
     * @throws IllegalArgumentException if the text is not NagMinder data
     */
    fun fromJson(text: String): AppData = try {
        val json = JSONObject(text)
        AppData(
            tasks = json.getJSONArray("tasks").objects().map { task ->
                val days = task.getJSONArray("days")
                Task(
                    id = task.getString("id"),
                    name = task.getString("name"),
                    notes = task.stringOrNull("notes"),
                    days = (0 until days.length()).map { index -> DayOfWeek.valueOf(days.getString(index)) }.toSet(),
                    time = LocalTime.parse(task.getString("time")),
                    alertStyle = AlertStyle.valueOf(task.getString("alertStyle")),
                    nag = task.getBoolean("nag"),
                    window = task.window(),
                    groupId = task.stringOrNull("groupId"),
                    enabled = task.getBoolean("enabled"),
                    createdAt = LocalDateTime.parse(task.getString("createdAt")),
                )
            },
            completions = json.getJSONArray("completions").objects().map { completion ->
                Completion(
                    taskId = completion.getString("taskId"),
                    date = LocalDate.parse(completion.getString("date")),
                    completedAt = LocalDateTime.parse(completion.getString("completedAt")),
                )
            },
            // Missing in files saved before 0.2.0
            groups = (json.optJSONArray("groups") ?: JSONArray()).objects().map { group ->
                Group(group.getString("id"), group.getString("name"), group.window())
            },
        )
    }
    catch (e: JSONException) {
        throw IllegalArgumentException("Not NagMinder data", e)
    }
    catch (e: DateTimeException) {
        throw IllegalArgumentException("Not NagMinder data", e)
    }

    /**
     * Load the saved data; an unreadable file is kept under another name and the app starts empty
     *
     * @param directory the app's files directory
     * @return the data, empty when nothing was saved
     */
    fun load(directory: File): AppData {
        val file = File(directory, DATA_FILE)
        if (!file.exists()) return AppData()
        return try {
            fromJson(file.readText())
        }
        catch (e: IllegalArgumentException) {
            file.renameTo(File(directory, "data.corrupt-${System.currentTimeMillis()}.json"))
            AppData()
        }
    }

    /**
     * Save the data, writing to a temporary file first so a crash cannot leave half a file
     *
     * @param directory the app's files directory
     * @param data the [AppData] to save
     */
    fun save(directory: File, data: AppData) {
        val file = File(directory, DATA_FILE)
        val temporaryFile = File(directory, "$DATA_FILE.tmp")
        temporaryFile.writeText(toJson(data))
        if (temporaryFile.renameTo(file)) return
        file.writeText(temporaryFile.readText())
        temporaryFile.delete()
    }

    /**
     * Drop completions too old to matter
     *
     * @param data the [AppData] to prune
     * @param today the current date
     * @return the data with the last 90 days of completions
     */
    fun prune(data: AppData, today: LocalDate): AppData {
        val oldest = today.minusDays(COMPLETION_DAYS_KEPT)
        return data.copy(completions = data.completions.filterNot { completion -> completion.date.isBefore(oldest) })
    }

    private fun JSONObject.putWindow(window: DateWindow) {
        put("startDate", window.start?.toString() ?: JSONObject.NULL)
        put("endDate", window.end?.toString() ?: JSONObject.NULL)
    }

    private fun JSONObject.window() =
        DateWindow(stringOrNull("startDate")?.let(LocalDate::parse), stringOrNull("endDate")?.let(LocalDate::parse))

    private fun JSONObject.stringOrNull(key: String): String? = if (isNull(key)) null else getString(key)

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map(::getJSONObject)
}
