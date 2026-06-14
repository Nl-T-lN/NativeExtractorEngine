package expo.modules.kaineticextractor.engine

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class PoTokenGenerator(private val context: Context) {
    private val TAG = "Kainetic_PoTokenGen"
    private var webPoTokenGenerator: PoTokenWebView? = null
    private val mutex = Mutex()

    suspend fun getWebClientPoToken(videoId: String, visitorData: String): PoTokenResult? = mutex.withLock {
        try {
            val generator = getGenerator() ?: return null
            val identifier = "$videoId$visitorData"
            val token = generator.generatePoToken(identifier)
            
            // WEB_REMIX often uses the same token for both
            PoTokenResult(
                playerRequestPoToken = token,
                streamingDataPoToken = token
            )
        } catch (e: Exception) {
            Log.e(TAG, "PoToken Generation failed: ${e.message}")
            if (e is BadWebViewException) {
                Log.w(TAG, "Re-initializing generator due to BadWebViewException")
                withContext(Dispatchers.Main) {
                    webPoTokenGenerator?.close()
                    webPoTokenGenerator = null
                }
            }
            null
        }
    }

    private suspend fun getGenerator(): PoTokenWebView? {
        if (webPoTokenGenerator != null && !webPoTokenGenerator!!.isExpired) {
            return webPoTokenGenerator
        }
        
        Log.d(TAG, "Creating new PoToken generator...")
        return withContext(Dispatchers.Main) {
            try {
                webPoTokenGenerator?.close()
                webPoTokenGenerator = PoTokenWebView.getNewPoTokenGenerator(context)
                webPoTokenGenerator
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create generator: ${e.message}")
                null
            }
        }
    }
}
