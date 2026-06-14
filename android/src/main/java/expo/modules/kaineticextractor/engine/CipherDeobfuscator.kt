package expo.modules.kaineticextractor.engine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import android.util.Log

object CipherDeobfuscator {
    private const val TAG = "Kainetic_CipherDeobf"
    private lateinit var appContext: Context
    private var cipherWebView: CipherWebView? = null
    private val mutex = Mutex()

    fun initialize(context: Context) { 
        appContext = context.applicationContext 
        Log.d(TAG, "Initialized with application context")
    }

    suspend fun deobfuscateStreamUrl(signatureCipher: String, videoId: String): String? = mutex.withLock {
        Log.d(TAG, "Deobfuscating signature for $videoId")
        try { deobfuscateInternal(signatureCipher) } catch (e: Exception) {
            Log.e(TAG, "Cipher error: ${e.message}, retrying with fresh JS...")
            PlayerJsFetcher.invalidateCache()
            withContext(Dispatchers.Main) {
                try { cipherWebView?.close() } catch (closeEx: Exception) {}
                cipherWebView = null
            }
            try { deobfuscateInternal(signatureCipher) } catch (re: Exception) { 
                Log.e(TAG, "Retry failed: ${re.message}")
                null 
            }
        }
    }

    private suspend fun deobfuscateInternal(cipher: String): String? {
        val params = cipher.split("&").associate { 
            val p = it.split("=")
            if (p.size == 2) Uri.decode(p[0]) to Uri.decode(p[1]) else "" to ""
        }
        val s = params["s"] ?: return null
        val sp = params["sp"] ?: "sig"
        val baseUrl = params["url"] ?: return null

        val wv = getWebView() ?: return null
        val decS = wv.deobfuscateSignature(s)
        val finalUrl = "$baseUrl&$sp=${Uri.encode(decS)}"
        Log.d(TAG, "Successfully deobfuscated signature")
        return finalUrl
    }

    suspend fun transformNParamInUrl(url: String): String {
        val nMatch = Regex("[?&]n=([^&]+)").find(url) ?: return url
        val nVal = Uri.decode(nMatch.groupValues[1])
        Log.d(TAG, "Transforming n-parameter: $nVal")
        return try {
            val wv = getWebView() ?: return url
            val transN = wv.transformN(nVal)
            val transformedUrl = url.replaceFirst(Regex("([?&])n=[^&]+"), "$1n=${Uri.encode(transN)}")
            Log.d(TAG, "Successfully transformed n-parameter")
            transformedUrl
        } catch (e: Exception) { 
            Log.w(TAG, "N-transform failed: ${e.message}")
            url 
        }
    }

    private suspend fun getWebView(): CipherWebView? {
        if (cipherWebView != null) return cipherWebView
        Log.d(TAG, "Creating new CipherWebView...")
        val res = withContext(Dispatchers.IO) { PlayerJsFetcher.getPlayerJs() } ?: return null
        val analysis = FunctionNameExtractor.analyzePlayerJs(res.first, res.second)
        
        return withContext(Dispatchers.Main) {
            if (cipherWebView == null) {
                cipherWebView = CipherWebView.create(appContext, res.first, analysis.sigInfo, analysis.nFuncInfo)
            }
            cipherWebView
        }
    }
}
