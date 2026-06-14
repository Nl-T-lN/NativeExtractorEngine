package expo.modules.kaineticextractor.engine

import android.content.Context
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import android.util.Log
import java.io.File
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class CipherWebView private constructor(
    context: Context,
    private val playerJs: String,
    private val sigInfo: FunctionNameExtractor.SigFunctionInfo?,
    private val nFuncInfo: FunctionNameExtractor.NFunctionInfo?,
    private val initContinuation: Continuation<CipherWebView>,
) {
    private val TAG = "Kainetic_CipherWebView"
    private val webView = WebView(context)
    private var sigContinuation: Continuation<String>? = null
    private var nContinuation: Continuation<String>? = null

    var nFunctionAvailable: Boolean = false
        private set
    var sigFunctionAvailable: Boolean = false
        private set

    init {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.allowFileAccess = true
        settings.blockNetworkLoads = true

        webView.addJavascriptInterface(this, "CipherBridge")
        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                Log.v(TAG, "JS: ${m.message()}")
                return super.onConsoleMessage(m)
            }
        }
    }

    fun loadPlayerJsFromFile() {
        Log.d(TAG, "Preparing player.js for injection...")
        val exports = buildList {
            sigInfo?.jsExpression?.let { add("window._cipherSigFunc = function(sig) { try { return ${it.replace("INPUT", "sig")}; } catch(e) { return null; } };") }
            ?: sigInfo?.name?.let { name ->
                val args = sigInfo.constantArgs?.joinToString(", ")
                if (args != null) add("window._cipherSigFunc = function(sig) { return $name($args, sig); };")
                else add("window._cipherSigFunc = typeof $name !== 'undefined' ? $name : null;")
            }

            nFuncInfo?.jsExpression?.let { add("window._nTransformFunc = function(n) { try { return ${it.replace("INPUT", "n")}; } catch(e) { return n; } };") }
            ?: nFuncInfo?.name?.let { name ->
                val args = nFuncInfo.constantArgs?.joinToString(", ")
                if (args != null) add("window._nTransformFunc = function(n) { return $name($args, n); };")
                else add("window._nTransformFunc = typeof $name !== 'undefined' ? $name : null;")
            }
        }

        val exportCode = "; " + exports.joinToString(" ")
        val modifiedJs = playerJs.replace("})(_yt_player);", "$exportCode })(_yt_player);")
        
        val cacheDir = File(webView.context.cacheDir, "cipher").apply { mkdirs() }
        val playerFile = File(cacheDir, "player.js")
        playerFile.writeText(modifiedJs)
        Log.d(TAG, "Player.js ready at: ${playerFile.absolutePath}")

        webView.loadDataWithBaseURL("file://${cacheDir.absolutePath}/", buildDiscoveryHtml(), "text/html", "utf-8", null)
    }

    private fun buildDiscoveryHtml(): String = """<!DOCTYPE html><html><head><script>
function deobfuscateSig(s) { 
    try { 
        var res = window._cipherSigFunc(s); 
        CipherBridge.onSigResult(String(res)); 
    } catch(e) { 
        CipherBridge.onSigError(e.message); 
    } 
}
function transformN(n) { 
    try { 
        var res = window._nTransformFunc(n); 
        CipherBridge.onNResult(String(res)); 
    } catch(e) { 
        CipherBridge.onNError(e.message); 
    } 
}
function discoverAndInit() {
    var nAvailable = typeof window._nTransformFunc === 'function';
    var sigAvailable = typeof window._cipherSigFunc === 'function';
    CipherBridge.onDiscoveryDone(sigAvailable ? "yes" : "", nAvailable ? "yes" : "", "");
    CipherBridge.onPlayerJsLoaded();
}
</script><script src="player.js" onload="discoverAndInit()" onerror="CipherBridge.onPlayerJsError('err')"></script></head><body></body></html>"""

    @JavascriptInterface fun onDiscoveryDone(s: String, n: String, i: String) { sigFunctionAvailable = s.isNotEmpty(); nFunctionAvailable = n.isNotEmpty() }
    @JavascriptInterface fun onPlayerJsLoaded() { Log.d(TAG, "Player JS Loaded"); initContinuation.resume(this) }
    @JavascriptInterface fun onPlayerJsError(e: String) { Log.e(TAG, "Player JS Error: $e"); initContinuation.resumeWithException(Exception(e)) }
    @JavascriptInterface fun onSigResult(r: String) { sigContinuation?.resume(r); sigContinuation = null }
    @JavascriptInterface fun onSigError(e: String) { sigContinuation?.resumeWithException(Exception(e)); sigContinuation = null }
    @JavascriptInterface fun onNResult(r: String) { nContinuation?.resume(r); nContinuation = null }
    @JavascriptInterface fun onNError(e: String) { nContinuation?.resumeWithException(Exception(e)); nContinuation = null }

    suspend fun deobfuscateSignature(s: String): String = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont -> sigContinuation = cont; webView.evaluateJavascript("deobfuscateSig('$s')", null) }
    }

    suspend fun transformN(n: String): String = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont -> nContinuation = cont; webView.evaluateJavascript("transformN('$n')", null) }
    }

    fun close() { 
        Log.d(TAG, "Closing CipherWebView")
        webView.onPause()
        webView.destroy() 
    }

    companion object {
        private const val TAG = "Kainetic_CipherWebView"
        suspend fun create(context: Context, js: String, s: FunctionNameExtractor.SigFunctionInfo?, n: FunctionNameExtractor.NFunctionInfo?): CipherWebView = 
            withContext(Dispatchers.Main) { 
                suspendCancellableCoroutine { cont -> 
                    CipherWebView(context, js, s, n, cont).loadPlayerJsFromFile() 
                } 
            }
    }
}
