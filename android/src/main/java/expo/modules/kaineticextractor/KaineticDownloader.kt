package expo.modules.kaineticextractor

import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import android.util.Log

class KaineticDownloader private constructor(private val client: OkHttpClient) : Downloader() {
    companion object {
        private var instance: KaineticDownloader? = null
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
        private const val CONSENT_COOKIE = "CONSENT=YES+cb.20210328-17-p0.en+FX+456"

        fun getInstance(): KaineticDownloader {
            if (instance == null) {
                val client = OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .build()
                instance = KaineticDownloader(client)
            }
            return instance!!
        }
    }

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBuilder = okhttp3.Request.Builder()
            .method(httpMethod, dataToSend?.toRequestBody())
            .url(url)
            .addHeader("User-Agent", USER_AGENT)
            .addHeader("Cookie", CONSENT_COOKIE)

        headers.forEach { (headerName, headerValueList) ->
            if (headerName.equals("User-Agent", ignoreCase = true)) return@forEach
            if (headerName.equals("Cookie", ignoreCase = true)) {
                 requestBuilder.addHeader(headerName, headerValueList[0] + "; " + CONSENT_COOKIE)
            } else if (headerValueList.size > 1) {
                requestBuilder.removeHeader(headerName)
                headerValueList.forEach { requestBuilder.addHeader(headerName, it) }
            } else if (headerValueList.size == 1) {
                requestBuilder.header(headerName, headerValueList[0])
            }
        }

        val okResponse = client.newCall(requestBuilder.build()).execute()

        if (okResponse.code == 429) {
            okResponse.close()
            throw ReCaptchaException("reCaptcha Challenge requested", url)
        }

        val body = okResponse.body?.string()
        val responseHeaders = okResponse.headers.toMultimap()
        val latestUrl = okResponse.request.url.toString()

        return Response(okResponse.code, okResponse.message, responseHeaders, body, latestUrl)
    }
}
