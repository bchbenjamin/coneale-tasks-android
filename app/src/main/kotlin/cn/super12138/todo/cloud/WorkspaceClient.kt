package cn.super12138.todo.cloud

import android.content.Context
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

internal data class Connection(val server: String, val token: String) {
    companion object {
        fun fromPairing(value: String): Connection {
            val bundle = JSONObject(value.trim())
            require(bundle.optInt("version") == 1) { "Unsupported pairing configuration." }
            return parse(bundle.getString("server"), bundle.getString("token"))
        }
        fun parse(server: String, token: String): Connection {
            val u = URI(server.trim().trimEnd('/'))
            require(u.scheme == "https" && !u.host.isNullOrBlank() && u.userInfo == null &&
                    u.query == null && u.fragment == null && (u.path.isNullOrEmpty() || u.path == "/")) {
                "Enter your HTTPS workspace origin, without a path."
            }
            require(token.matches(Regex("ct_[A-Za-z0-9_-]{43}"))) { "Invalid device key." }
            return Connection(u.toString().trimEnd('/'), token)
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
            if (body != null) {
                c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            if (c.responseCode !in 200..299) throw IllegalStateException("Workspace request failed (" + c.responseCode + ")")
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
