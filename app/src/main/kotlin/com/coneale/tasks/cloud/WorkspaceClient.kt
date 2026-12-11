package com.coneale.tasks.cloud

import android.content.Context
import com.coneale.tasks.BuildConfig
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.HttpURLConnection
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class WorkspaceInputError(message: String) : IllegalArgumentException(message)
internal class WorkspaceHttpError(val status: Int) : IllegalStateException("Workspace request failed ($status)")
internal fun safeWorkspaceError(e: Exception): String = when (e) {
    is WorkspaceInputError -> e.message ?: "Invalid connection details."
    is WorkspaceHttpError -> when(e.status) {
        401, 403 -> "Device key not authorized. Create a new key in workspace settings."
        404 -> "Workspace endpoint not found. Check the server URL and version."
        426 -> "Your workspace requires a newer Coneale Tasks app."
        else -> "Workspace request failed (${e.status})."
    }
    is java.net.UnknownHostException -> "Workspace server not found. Check the server URL."
    is java.net.SocketTimeoutException -> "Workspace connection timed out. Try again."
    is javax.net.ssl.SSLException -> "Secure connection failed. Check the server HTTPS certificate."
    is java.io.IOException -> "Could not reach the workspace. Check your connection."
    is org.json.JSONException -> "Unexpected workspace response. Check the server version."
    else -> "Request failed. Try again."
}
internal data class Connection(val server: String, val token: String) {
    companion object {
        private val keyPattern = Regex("ct_[A-Za-z0-9_-]{43}")
        fun isDeviceKey(value: String) = keyPattern.matches(value.trim())
        fun fromPairing(value: String): Connection {
            val input = value.trim()
            if (isDeviceKey(input)) throw WorkspaceInputError("Device key detected. Enter your workspace URL to continue.")
            val bundle = try { JSONObject(input) } catch (_: org.json.JSONException) {
                throw WorkspaceInputError("Paste the full pairing configuration, or enter a server URL and device key.")
            }
            if (bundle.optInt("version") != 1) throw WorkspaceInputError("Unsupported pairing configuration.")
            return parse(bundle.optString("server"), bundle.optString("token"))
        }
        fun parse(server: String, token: String): Connection {
            val u = try { URI(server.trim().trimEnd('/')) } catch (_: Exception) {
                throw WorkspaceInputError("Enter your HTTPS workspace origin, without a path.")
            }
            if (u.scheme != "https" || u.host.isNullOrBlank() || u.userInfo != null ||
                    u.query != null || u.fragment != null || !(u.path.isNullOrEmpty() || u.path == "/")) {
                throw WorkspaceInputError("Enter your HTTPS workspace origin, without a path.")
            }
            if (!isDeviceKey(token)) throw WorkspaceInputError("Invalid device key.")
            return Connection(u.toString().trimEnd('/'), token.trim())
        }
    }
}
internal object DeviceConnection {
    private const val ALIAS = "coneale-workspace-key"
    private fun prefs(context: Context) = context.getSharedPreferences("coneale_workspace", Context.MODE_PRIVATE)
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (ks.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    fun save(context: Context, connection: Connection) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val plaintext = JSONObject().put("server", connection.server).put("token", connection.token).toString().toByteArray()
        val encrypted = cipher.doFinal(plaintext)
        check(prefs(context).edit().putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("data", Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit())
    }
    fun read(context: Context): Connection? = runCatching {
        val data = prefs(context).getString("data", null) ?: return null
        val iv = Base64.decode(prefs(context).getString("iv", null), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        val json = JSONObject(String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP))))
        Connection.parse(json.getString("server"), json.getString("token"))
    }.getOrNull()
    fun clear(context: Context) { prefs(context).edit().clear().commit() }
}
internal class WorkspaceClient(private val connection: Connection) {
    suspend fun request(path: String, method: String = "GET", body: JSONObject? = null): String = withContext(Dispatchers.IO) {
        require(path.startsWith("/api/") && !path.contains(".."))
        val c = URI(connection.server + path).toURL().openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false; c.connectTimeout = 10000; c.readTimeout = if (path == "/api/beeper/sync") 120000 else 20000
            c.requestMethod = method; c.setRequestProperty("Authorization", "Bearer " + connection.token)
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("X-Coneale-Android-Version", BuildConfig.VERSION_CODE.toString())
            if (body != null) {
                c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            if (c.responseCode !in 200..299) throw WorkspaceHttpError(c.responseCode)
            if (c.responseCode == 204) return@withContext ""
            c.inputStream.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = stream.read(buffer); if (n == -1) break
                    require(out.size() + n <= 8 * 1024 * 1024) { "Workspace response too large" }
                    out.write(buffer, 0, n)
                }
                out.toString("UTF-8")
            }
        } finally { c.disconnect() }
    }
    suspend fun compatibility(): JSONObject? = try {
        JSONObject(request("/api/android/compatibility"))
    } catch (e: WorkspaceHttpError) {
        // Servers predating the compatibility contract may deny this route.
        if (e.status == 404 || e.status == 403) null else throw e
    }
    suspend fun lists() = JSONArray(request("/api/organization/lists")).objects()
    suspend fun details() = JSONObject(request("/api/organization/details"))
    suspend fun tasks(): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        for (offset in 0..100000 step 200) {
            val page = JSONArray(request("/api/tasks?limit=200&offset=$offset")).objects()
            result.addAll(page); if (page.size < 200) return result
        }
        error("Workspace task limit exceeded")
    }
    suspend fun sync() = request("/api/beeper/sync", "POST")
    suspend fun upcoming() = JSONArray(request("/api/organization/reminders/upcoming")).objects()
    suspend fun reminders() = JSONArray(request("/api/organization/reminders")).objects()
}
internal fun JSONArray.objects() = List(length()) { getJSONObject(it) }
internal fun JSONObject.stringOrNull(key: String) = if (isNull(key)) null else optString(key)
internal fun JSONObject.taskId(): String = getString("id").also { require(it.matches(Regex("[0-9a-fA-F-]{36}"))) }
