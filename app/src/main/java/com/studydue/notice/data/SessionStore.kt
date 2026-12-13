package com.studydue.notice.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.CookieManager
import okhttp3.Cookie
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/** Stores only session cookies, encrypted at rest and cached in memory for parallel requests. */
class SessionStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("secure_session", Context.MODE_PRIVATE)

    val hasSession: Boolean get() = readHeaders().values.any { it.isNotBlank() }

    fun cookieHeader(host: String): String = readHeaders()[host].orEmpty()

    fun cookiesFor(host: String): List<Cookie> = parsePairs(cookieHeader(host)).map { (name, value) ->
        Cookie.Builder().name(name).value(value).hostOnlyDomain(host).path("/").secure().build()
    }

    fun saveWebCookieHeaders(headers: Map<String, String>) = synchronized(sessionLock) {
        val merged = readHeaders().toMutableMap()
        headers.forEach { (host, header) ->
            if (header.isNotBlank()) merged[host] = header
        }
        writeHeaders(merged)
    }

    fun saveNetworkCookies(host: String, cookies: List<Cookie>) = synchronized(sessionLock) {
        if (cookies.isEmpty()) return@synchronized
        val pairs = parsePairs(cookieHeader(host)).toMutableMap()
        cookies.forEach { cookie ->
            if (cookie.expiresAt < System.currentTimeMillis()) pairs.remove(cookie.name)
            else pairs[cookie.name] = cookie.value
        }
        val headers = readHeaders().toMutableMap()
        headers[host] = pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
        writeHeaders(headers)
    }

    fun restoreToWebView() {
        val manager = CookieManager.getInstance()
        manager.setAcceptCookie(true)
        readHeaders().forEach { (host, header) ->
            parsePairs(header).forEach { (name, value) ->
                manager.setCookie("https://$host/", "$name=$value; Path=/; Secure")
            }
        }
        manager.flush()
    }

    fun clear() = synchronized(sessionLock) {
        cachedHeaders = emptyMap()
        prefs.edit().remove(KEY_COOKIES).apply()
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }

    private fun readHeaders(): Map<String, String> {
        cachedHeaders?.let { return it }
        return synchronized(sessionLock) {
            cachedHeaders?.let { return@synchronized it }
            val encrypted = prefs.getString(KEY_COOKIES, null)
            val headers = if (encrypted == null) {
                emptyMap()
            } else {
                runCatching {
                    val json = JSONObject(decrypt(encrypted))
                    buildMap {
                        json.keys().forEach { key -> put(key, json.optString(key)) }
                    }
                }.getOrDefault(emptyMap())
            }
            cachedHeaders = headers
            headers
        }
    }

    private fun writeHeaders(headers: Map<String, String>) {
        val json = JSONObject()
        headers.forEach { (host, header) -> json.put(host, header) }
        cachedHeaders = headers.toMap()
        prefs.edit().putString(KEY_COOKIES, encrypt(json.toString())).apply()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val payload = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val payload = Base64.decode(value, Base64.NO_WRAP)
        require(payload.size > 12) { "Invalid encrypted payload" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, payload.copyOfRange(0, 12)))
        return String(cipher.doFinal(payload.copyOfRange(12, payload.size)), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): javax.crypto.SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun parsePairs(header: String): Map<String, String> = header.split(';').mapNotNull { part ->
        val item = part.trim()
        val index = item.indexOf('=')
        if (index <= 0) null else item.substring(0, index) to item.substring(index + 1)
    }.toMap()

    companion object {
        private const val KEY_ALIAS = "chaoxing_session_key"
        private const val KEY_COOKIES = "cookies"
        private val sessionLock = Any()

        @Volatile
        private var cachedHeaders: Map<String, String>? = null

        val HOSTS = listOf(
            "i.chaoxing.com",
            "mooc1.chaoxing.com",
            "mooc2-ans.chaoxing.com",
            "mooc1-api.chaoxing.com"
        )
    }
}
