package app.videohook.data

import app.videohook.engine.Failure
import app.videohook.engine.Format
import org.json.JSONArray
import org.json.JSONObject

enum class Status { QUEUED, RUNNING, PAUSED, DONE, FAILED, CANCELED }

data class SavedFile(val uri: String, val mimeType: String)

data class DownloadItem(
    val id: String,
    val url: String,
    val format: Format,
    val status: Status = Status.QUEUED,
    val title: String? = null,
    val files: List<SavedFile> = emptyList(),
    val failure: Failure? = null,
    val failureDetail: String? = null,
    /** When it was added, in milliseconds. 0 for items from before the app kept this. */
    val addedAt: Long = 0,
    val seconds: Int? = null,
    val progress: Float? = null,
    // Live values, not kept between runs.
    val bytesPerSecond: Long? = null,
    val etaSeconds: Int? = null,
    val processing: Boolean = false,
) {
    val isActive get() = status == Status.QUEUED || status == Status.RUNNING

    /** Whether the part that was already downloaded is still useful. */
    val keepsPart get() = isActive || status == Status.PAUSED || (status == Status.FAILED && failure == Failure.NETWORK)

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("url", url)
        .put("format", format.name)
        .put("status", status.name)
        .putOpt("title", title)
        .put("addedAt", addedAt)
        .putOpt("seconds", seconds)
        .putOpt("progress", progress?.toDouble())
        .putOpt("failure", failure?.name)
        .putOpt("failureDetail", failureDetail)
        .put(
            "files",
            JSONArray().also { array ->
                files.forEach { array.put(JSONObject().put("uri", it.uri).put("mimeType", it.mimeType)) }
            },
        )

    companion object {
        fun fromJson(json: JSONObject): DownloadItem {
            val status = Status.entries.firstOrNull { it.name == json.getString("status") } ?: Status.FAILED
            val files = json.optJSONArray("files") ?: JSONArray()
            return DownloadItem(
                id = json.getString("id"),
                url = json.getString("url"),
                format = Format.parse(json.optString("format")),
                // Android closed the app in the middle. The part that arrived is still there to continue from.
                status = if (status == Status.QUEUED || status == Status.RUNNING) Status.PAUSED else status,
                title = json.optString("title").ifEmpty { null },
                files = List(files.length()) { index ->
                    files.getJSONObject(index).let { SavedFile(it.getString("uri"), it.getString("mimeType")) }
                },
                failure = if (status == Status.FAILED) Failure.parse(json.optString("failure")) else null,
                failureDetail = json.optString("failureDetail").ifEmpty { null },
                addedAt = json.optLong("addedAt"),
                seconds = json.optInt("seconds").takeIf { it > 0 },
                progress = json.optDouble("progress").takeUnless { it.isNaN() }?.toFloat(),
            )
        }
    }
}
