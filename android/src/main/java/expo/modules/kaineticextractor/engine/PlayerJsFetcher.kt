package expo.modules.kaineticextractor.engine

import okhttp3.OkHttpClient
import okhttp3.Request
import android.util.Log

object PlayerJsFetcher {
    private val client = OkHttpClient.Builder().build()
    private var cachedJs: Pair<String, String>? = null

    fun getPlayerJs(forceRefresh: Boolean = false): Pair<String, String>? {
        if (!forceRefresh && cachedJs != null) return cachedJs

        try {
            // Using a trending music video to get the most recent player.js
            val watchPage = client.newCall(Request.Builder().url("https://www.youtube.com/watch?v=J7p4bzqLvCw").build()).execute().body?.string() ?: return null
            val jsPath = Regex("""/s/player/[a-f0-9]+/player_ias\.vflset/[^/]*/base\.js""").find(watchPage)?.groupValues?.get(0) ?: return null
            val hash = jsPath.split("/")[3]
            val js = client.newCall(Request.Builder().url("https://www.youtube.com$jsPath").build()).execute().body?.string() ?: return null
            cachedJs = js to hash
            return cachedJs
        } catch (e: Exception) {
            Log.e("PlayerJsFetcher", "Error: ${e.message}")
            return null
        }
    }

    fun invalidateCache() { cachedJs = null }
}
