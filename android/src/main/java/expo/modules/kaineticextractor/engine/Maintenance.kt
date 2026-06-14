package expo.modules.kaineticextractor.engine

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.regex.Pattern

object Maintenance {
    private const val TAG = "Kainetic_Maintenance"
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .build()

    private var cachedVisitorData: String? = null
    private var cachedCookies: String? = null
    private var lastUpdate: Long = 0

    data class Session(val visitorData: String, val cookies: String)

    fun getSession(forceRefresh: Boolean = false): Session? {
        if (!forceRefresh && cachedVisitorData != null && (System.currentTimeMillis() - lastUpdate < 3600000)) {
            return Session(cachedVisitorData!!, cachedCookies!!)
        }

        try {
            Log.d(TAG, "Refreshing session data...")
            val request = Request.Builder()
                .url("https://www.youtube.com")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.3")
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string() ?: ""
                
                // 1. Extract Visitor Data
                val visitorData = extractVisitorData(body) ?: "Cgt4ekZ3OFR0YzhBdyiMjuGSBg%3D%3D"
                
                // 2. Extract Cookies
                val cookies = response.headers("Set-Cookie").joinToString("; ") { it.split(";")[0] }
                
                cachedVisitorData = visitorData
                cachedCookies = cookies
                lastUpdate = System.currentTimeMillis()
                
                Log.d(TAG, "New Session - VisitorData: $visitorData")
                return Session(visitorData, cookies)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to refresh session: ${e.message}")
            return null
        }
    }

    private fun extractVisitorData(html: String): String? {
        val pattern = Pattern.compile("visitorData\":\"([^\"]+)\"")
        val matcher = pattern.matcher(html)
        return if (matcher.find()) matcher.group(1) else null
    }
}
