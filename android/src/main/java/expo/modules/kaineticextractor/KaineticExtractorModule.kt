package expo.modules.kaineticextractor

import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.Promise
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import expo.modules.kaineticextractor.engine.*

class KaineticExtractorModule : Module() {
    private val TAG = "KaineticExtractor"
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
    
    private var poTokenGenerator: PoTokenGenerator? = null

    override fun definition() = ModuleDefinition {
        Name("KaineticExtractor")

        OnCreate {
            try {
                Log.d(TAG, "Initializing Native Engine...")
                val context = appContext.reactContext ?: return@OnCreate
                NewPipe.init(KaineticDownloader.getInstance())
                CipherDeobfuscator.initialize(context)
                poTokenGenerator = PoTokenGenerator(context)
                Log.d(TAG, "Native Engine Ready")
            } catch (e: Exception) {
                Log.e(TAG, "Initialization failure", e)
            }
        }

        AsyncFunction("getAudioStreamUrl") { videoId: String, promise: Promise ->
            CoroutineScope(Dispatchers.IO).launch {
                val startTime = System.currentTimeMillis()
                try {
                    Log.d(TAG, ">>> ROBUST EXTRACTION START: $videoId")
                    
                    // 1. Get Session (Cookies + VisitorData)
                    val session = Maintenance.getSession()
                    val visitorData = session?.visitorData ?: "Cgt4ekZ3OFR0YzhBdyiMjuGSBg%3D%3D"
                    val cookies = session?.cookies ?: ""

                    // 2. Get Signature Timestamp (STS)
                    val playerJsRes = PlayerJsFetcher.getPlayerJs()
                    var sts = FunctionNameExtractor.extractSignatureTimestamp(playerJsRes?.first ?: "")
                    if (sts == null) {
                        try { sts = YoutubeJavaScriptPlayerManager.getSignatureTimestamp(videoId) } catch (e: Exception) { sts = 20613 }
                    }
                    Log.d(TAG, "STS: $sts")

                    // 3. Generate PoToken (using session data to be consistent)
                    val poTokenResult = poTokenGenerator?.getWebClientPoToken(videoId, visitorData)

                    // 4. Layered Client Fallback (Metrolist Future Versions)
                    val clients = listOf(
                        // WEB_REMIX: Most stable for audio, works best with PoToken
                        ClientInfo("WEB_REMIX", "67", "1.20260213.01.00", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.3", usePoToken = true),
                        // ANDROID_VR: High bitrate fallback
                        ClientInfo("ANDROID_VR", "28", "1.61.48", "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12; en_US; Oculus Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)", usePoToken = true),
                        // TVHTML5: Last resort
                        ClientInfo("TVHTML5", "7", "7.20250211.00.00", "Mozilla/5.0 (SMART-TV; Linux; Tizen 4.0.0.2) AppleWebkit/605.1.15 (KHTML, like Gecko) SamsungBrowser/9.2 TV Safari/605.1.15")
                    )

                    for (clientInfo in clients) {
                        try {
                            Log.d(TAG, "Trying Layer: ${clientInfo.name}")
                            val playerPoToken = if (clientInfo.usePoToken) poTokenResult?.playerRequestPoToken else null
                            val response = fetchPlayerResponse(videoId, clientInfo, sts, playerPoToken, visitorData, cookies)
                            
                            if (response != null) {
                                val playability = response.optJSONObject("playabilityStatus")
                                val status = playability?.optString("status", "")
                                if (status == "OK") {
                                    val stream = findBestAudioStream(response, videoId, poTokenResult?.streamingDataPoToken)
                                    if (stream != null) {
                                        val url = stream["url"] as String
                                        if (validateStream(url, clientInfo.ua)) {
                                            Log.d(TAG, "SUCCESS: ${clientInfo.name} (${System.currentTimeMillis() - startTime}ms)")
                                            stream["source"] = "robust_${clientInfo.name.lowercase()}"
                                            promise.resolve(stream)
                                            return@launch
                                        }
                                    }
                                } else {
                                    val reason = playability?.optString("reason", "Unknown block")
                                    Log.w(TAG, "Layer ${clientInfo.name} blocked: $status ($reason)")
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Layer error (${clientInfo.name})", e)
                        }
                    }

                    // 5. Emergency: Piped
                    val pipedStream = fetchPipedStream(videoId)
                    if (pipedStream != null) {
                        Log.d(TAG, "SUCCESS: Piped emergency")
                        pipedStream["source"] = "piped_emergency"
                        promise.resolve(pipedStream)
                        return@launch
                    }

                    promise.reject("EXTRACTION_FAILED", "YouTube is blocking this device even with PoToken and Session data.", null)

                } catch (e: Exception) {
                    Log.e(TAG, "Critical extraction failure", e)
                    promise.reject("EXTRACTION_FAILED", e.message ?: "Unknown native error", e)
                }
            }
        }
    }

    data class ClientInfo(val name: String, val id: String, val version: String, val ua: String, val usePoToken: Boolean = false)

    private fun fetchPlayerResponse(videoId: String, clientInfo: ClientInfo, sts: Int?, poToken: String?, visitorData: String, cookies: String): JSONObject? {
        return try {
            val url = "https://www.youtube.com/youtubei/v1/player?key=AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw"
            val payload = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", clientInfo.name)
                        put("clientVersion", clientInfo.version)
                        put("userAgent", clientInfo.ua)
                        put("hl", "en")
                        put("gl", "US")
                        put("visitorData", visitorData)
                    })
                })
                put("videoId", videoId)
                if (sts != null) {
                    put("playbackContext", JSONObject().apply {
                        put("contentPlaybackContext", JSONObject().apply {
                            put("signatureTimestamp", sts)
                        })
                    })
                }
                if (poToken != null) {
                    put("serviceIntegrityDimensions", JSONObject().apply {
                        put("poToken", poToken)
                    })
                }
            }

            val requestBuilder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .header("User-Agent", clientInfo.ua)
                .header("X-YouTube-Client-Name", clientInfo.id)
                .header("X-YouTube-Client-Version", clientInfo.version)
                .header("X-Goog-Api-Format-Version", "2")
            
            if (cookies.isNotEmpty()) {
                requestBuilder.header("Cookie", cookies)
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (response.isSuccessful) JSONObject(response.body?.string() ?: "{}") else null
            }
        } catch (e: Exception) { null }
    }

    private suspend fun findBestAudioStream(playerResponse: JSONObject, videoId: String, streamingPoToken: String?): MutableMap<String, Any>? {
        return try {
            val streamingData = playerResponse.optJSONObject("streamingData") ?: return null
            val formats = (streamingData.optJSONArray("adaptiveFormats") ?: streamingData.optJSONArray("formats")) ?: return null
            
            var bestFormat: JSONObject? = null
            var maxBitrate = 0
            
            for (i in 0 until formats.length()) {
                val f = formats.getJSONObject(i)
                if (f.optString("mimeType", "").contains("audio")) {
                    val bitrate = f.optInt("bitrate", 0)
                    if (bitrate > maxBitrate) {
                        maxBitrate = bitrate
                        bestFormat = f
                    }
                }
            }
            
            bestFormat?.let { f ->
                var streamUrl = f.optString("url", "")
                if (streamUrl.isEmpty()) {
                    val cipher = f.optString("signatureCipher", f.optString("cipher", ""))
                    if (cipher.isNotEmpty()) {
                        streamUrl = CipherDeobfuscator.deobfuscateStreamUrl(cipher, videoId) ?: ""
                    }
                }
                
                if (streamUrl.isNotEmpty()) {
                    streamUrl = CipherDeobfuscator.transformNParamInUrl(streamUrl)
                    if (streamingPoToken != null) {
                        val sep = if ("?" in streamUrl) "&" else "?"
                        streamUrl = "$streamUrl${sep}pot=$streamingPoToken"
                    }
                    mutableMapOf(
                        "url" to streamUrl,
                        "mimeType" to f.optString("mimeType", "audio/mp4"),
                        "bitrate" to f.optInt("bitrate", 0)
                    )
                } else null
            }
        } catch (e: Exception) { null }
    }

    private fun validateStream(url: String, ua: String): Boolean {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Range", "bytes=0-999")
                .head()
                .build()
            client.newCall(request).execute().use { 
                Log.d(TAG, "HEAD status: ${it.code}")
                it.isSuccessful || it.code == 302 || it.code == 206
            }
        } catch (e: Exception) { false }
    }

    private fun fetchPipedStream(videoId: String): MutableMap<String, Any>? {
        val instances = listOf("https://pipedapi.kavin.rocks", "https://api.piped.projectsegfau.lt")
        for (instance in instances) {
            try {
                val request = Request.Builder().url("$instance/streams/$videoId").build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val json = JSONObject(response.body?.string() ?: "{}")
                        val audioStreams = json.optJSONArray("audioStreams")
                        if (audioStreams != null && audioStreams.length() > 0) {
                            val best = audioStreams.getJSONObject(0)
                            return mutableMapOf(
                                "url" to best.getString("url"),
                                "mimeType" to best.getString("mimeType"),
                                "bitrate" to best.getInt("bitrate")
                            )
                        }
                    }
                }
            } catch (e: Exception) { continue }
        }
        return null
    }
}
