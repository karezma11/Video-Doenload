package app.videohook.update

import org.json.JSONObject

/** A published version of this app. [file] is null when it has none for this phone's processor. */
data class Release(val version: String, val notes: String, val file: ReleaseFile?) {
    companion object {
        /** Reads GitHub's answer about a release. [abis] are the phone's processor types, best first. */
        fun parse(json: String, abis: List<String>): Release {
            val release = JSONObject(json)
            val assets = release.getJSONArray("assets")
            val files = (0 until assets.length()).map(assets::getJSONObject).filter { it.optString("state") == "uploaded" }
            return Release(
                version = release.getString("tag_name").removePrefix("v"),
                notes = release.optString("body").replace("\r\n", "\n").trim(),
                file = abis.firstNotNullOfOrNull { abi -> files.firstOrNull { it.getString("name").isFor(abi) } }?.let {
                    ReleaseFile(
                        name = it.getString("name"),
                        url = it.getString("browser_download_url"),
                        size = it.getLong("size"),
                        sha256 = it.optString("digest").takeIf { digest -> digest.startsWith("sha256:") }?.removePrefix("sha256:"),
                    )
                },
            )
        }

        /** "video-hook-1.2.0-arm64-v8a.apk" is for arm64-v8a, and "...-x86_64.apk" isn't for x86. */
        private fun String.isFor(abi: String) = endsWith(".apk") && Regex("-${Regex.escape(abi)}(?!\\w)") in this

        /** Compares versions such as "1.10.0" and "1.9" number by number. */
        fun isNewer(version: String, than: String): Boolean {
            fun parts(text: String) = Regex("""\d+""").findAll(text).map { it.value.toInt() }.toList()
            val a = parts(version)
            val b = parts(than)
            for (i in 0 until maxOf(a.size, b.size)) {
                val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
                if (difference != 0) return difference > 0
            }
            return false
        }
    }
}

data class ReleaseFile(val name: String, val url: String, val size: Long, val sha256: String?)
