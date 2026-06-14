package expo.modules.kaineticextractor.engine

import android.util.Base64
import java.util.regex.Pattern

object JavaScriptUtil {
    fun parseChallengeData(responseBody: String): String {
        val pattern = Pattern.compile("(\\[\"bg\",\".*?\"])")
        val matcher = pattern.matcher(responseBody)
        if (matcher.find()) {
            return matcher.group(1) ?: "[]"
        }
        return "[]"
    }

    fun parseIntegrityTokenData(responseBody: String): Pair<String, Long> {
        val integrityTokenPattern = Pattern.compile("\"([A-Za-z0-9_-]{10,})\"")
        val integrityTokenMatcher = integrityTokenPattern.matcher(responseBody)
        val integrityToken = if (integrityTokenMatcher.find()) integrityTokenMatcher.group(1) ?: "" else ""

        val expirationPattern = Pattern.compile(",(\\d{3,})\\b")
        val expirationMatcher = expirationPattern.matcher(responseBody)
        val expiration = if (expirationMatcher.find()) expirationMatcher.group(1)?.toLong() ?: 7200L else 7200L

        return Pair(integrityToken, expiration)
    }

    fun stringToU8(s: String): String {
        val bytes = s.toByteArray(Charsets.UTF_8)
        return "[" + bytes.joinToString(",") { (it.toInt() and 0xFF).toString() } + "]"
    }

    fun u8ToBase64(u8String: String): String {
        val parts = u8String.split(",")
        val bytes = ByteArray(parts.size)
        for (i in parts.indices) {
            bytes[i] = parts[i].trim().toInt().toByte()
        }
        return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE)
    }
}
