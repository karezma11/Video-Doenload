package app.videohook.data

import app.videohook.engine.Failure
import app.videohook.engine.Format
import org.json.JSONArray
import org.json.JSONObject

enum class Status { QUEUED, RUNNING, DONE, FAILED, CANCELED }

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
    // Live values, not kept between runs.
    val progress: Float? = null,
    val bytesPerSecond: Long? = null,
    val etaSeconds: Int? = null,
    val processing: Boolean = false,
) {
    val isActive get() = status == Status.QUEUED || status == Status.RUNNING

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("url", url)
        .put("format", format.name)
        .put("status", status.name)
        .putOpt("title", title)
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
            val interrupted = status == Status.QUEUED || status == Status.RUNNING
            val files = json.optJSONArray("files") ?: JSONArray()
            return DownloadItem(
                id = json.getString("id"),
                url = json.getString("url"),
                format = Format.parse(json.optString("format")),
                // Nothing survives the app being closed mid-download, so offer a retry instead.
                status = if (interrupted) Status.FAILED else status,
                title = json.optString("title").ifEmpty { null },
                files = List(files.length()) { index ->
                    files.getJSONObject(index).let { SavedFile(it.getString("uri"), it.getString("mimeType")) }
                },
                failure = when {
                    interrupted -> Failure.INTERRUPTED
                    status == Status.FAILED -> Failure.parse(json.optString("failure"))
                    else -> null
                },
                failureDetail = json.optString("failureDetail").ifEmpty { null },
            )
        }
    }
}
