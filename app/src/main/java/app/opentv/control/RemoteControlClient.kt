/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.control

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.opentv.BuildConfig
import app.opentv.core.ServiceLocator
import app.opentv.data.model.SourceKind
import app.opentv.data.model.Source
import app.opentv.data.repo.CatalogRepository
import app.opentv.data.repo.SourceRepository
import app.opentv.isRunningOnTelevision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.KeyStore
import java.security.spec.MGF1ParameterSpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

/** Device side of the optional, owner-operated Supabase control plane. */
class RemoteControlClient(context: Context) {
    private val app = context.applicationContext
    private val graph = ServiceLocator.get(app)
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val baseUrl = BuildConfig.CONTROL_SUPABASE_URL.trim().trimEnd('/')
    private val anonKey = BuildConfig.CONTROL_SUPABASE_ANON_KEY.trim()

    val isConfigured: Boolean get() = baseUrl.startsWith("https://") && anonKey.isNotBlank()
    val deviceId: String? get() = prefs.getString(KEY_DEVICE_ID, null)
    val isEnrolled: Boolean get() = deviceId != null && readDeviceToken() != null

    data class ResultState(val ok: Boolean, val message: String)
    data class SetupSession(val token: String, val url: String, val manualUrl: String, val code: String, val newDeviceToken: String?)
    data class SetupPoll(val ready: Boolean, val source: Source? = null, val error: String? = null)

    suspend fun startCloudSetup(): SetupSession = withContext(Dispatchers.IO) {
        if (!isConfigured) error("El panel remoto no está configurado en esta compilación.")
        val pageUrl = BuildConfig.CONTROL_SETUP_URL.trim()
        if (!pageUrl.startsWith("https://")) error("Falta configurar la URL HTTPS de la página de acceso.")
        val token = ByteArray(32).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        val code = "%04d".format(SecureRandom().nextInt(10_000))
        val existingDeviceToken = readDeviceToken()
        val candidateDeviceToken = existingDeviceToken ?: ByteArray(32).also(SecureRandom()::nextBytes).let {
            Base64.encodeToString(it, Base64.NO_WRAP)
        }
        val publicKey = deviceKeyPair().public.encoded
        request(
            "device-setup-start", "POST", token = existingDeviceToken, body = JSONObject()
                .put("token", token)
                .put("code", code)
                .put("deviceToken", candidateDeviceToken)
                .put("brand", Build.MANUFACTURER.take(80))
                .put("model", Build.MODEL.take(120))
                .put("appVersion", BuildConfig.VERSION_NAME)
                .put("publicKey", Base64.encodeToString(publicKey, Base64.NO_WRAP)),
        )
        val cleanPage = pageUrl.substringBefore('?').substringBefore('#')
        SetupSession(token, "$cleanPage?code=$code", cleanPage, code, candidateDeviceToken)
    }

    suspend fun pollCloudSetup(session: SetupSession): SetupPoll = withContext(Dispatchers.IO) {
        try {
            val response = request("device-setup-poll", "POST", body = JSONObject().put("token", session.token))
            if (!response.optBoolean("ready")) return@withContext SetupPoll(false)
            val deviceId = response.getString("deviceId")
            val deviceToken = session.newDeviceToken
            if (!deviceToken.isNullOrBlank()) {
                saveDeviceToken(deviceToken)
                prefs.edit().putString(KEY_DEVICE_ID, deviceId).apply()
                RemoteControlWorker.schedule(app)
            }
            SetupPoll(true, decryptInitialSource(response.getJSONObject("encryptedPayload")))
        } catch (error: Exception) {
            SetupPoll(false, error = error.message ?: "No se pudo consultar el panel.")
        }
    }

    /** Registers every locally configured IPTV provider on TV and mobile devices. */
    suspend fun registerSavedSources(): ResultState = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext ResultState(true, "")
        val sources = graph.sourceRepository.all().take(32)
        if (sources.isEmpty()) return@withContext ResultState(true, "")
        try {
            val providers = JSONArray().apply {
                sources.forEach { source ->
                    put(JSONObject()
                        .put("id", source.id)
                        .put("name", source.name)
                        .put("kind", source.kind.name)
                        .put("url", source.url)
                        .put("username", source.username.orEmpty())
                        .put("password", source.password.orEmpty())
                        .put("macAddress", source.macAddress.orEmpty())
                        .put("epgUrl", source.epgUrl.orEmpty()))
                }
            }
            val currentToken = readDeviceToken()
            val candidateToken = currentToken ?: Base64.encodeToString(
                ByteArray(32).also(SecureRandom()::nextBytes), Base64.NO_WRAP,
            )
            val response = request(
                "device-register", "POST", token = currentToken, body = JSONObject()
                    .put("deviceToken", candidateToken)
                    .put("publicKey", Base64.encodeToString(deviceKeyPair().public.encoded, Base64.NO_WRAP))
                    .put("brand", Build.MANUFACTURER.take(80))
                    .put("model", Build.MODEL.take(120))
                    .put("label", sources.firstOrNull()?.name?.trim()?.takeIf { it.isNotBlank() }?.take(80) ?: Build.MODEL.take(80))
                    .put("appVersion", BuildConfig.VERSION_NAME)
                    .put("providers", providers),
            )
            if (currentToken == null) {
                saveDeviceToken(candidateToken)
            }
            prefs.edit().putString(KEY_DEVICE_ID, response.getString("deviceId")).apply()
            RemoteControlWorker.schedule(app)
            ResultState(true, "")
        } catch (error: Exception) {
            ResultState(false, error.message ?: "No se pudo registrar el televisor en el panel.")
        }
    }

    private fun decryptInitialSource(envelope: JSONObject): Source {
        val keyBytes = decodeBase64(envelope.getString("wrappedKey"))
        val iv = decodeBase64(envelope.getString("iv"))
        val ciphertext = decodeBase64(envelope.getString("ciphertext"))
        val unwrap = Cipher.getInstance("RSA/ECB/OAEPPadding")
        unwrap.init(
            Cipher.DECRYPT_MODE,
            deviceKeyPair().private,
            OAEPParameterSpec("SHA-1", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT),
        )
        val aesBytes = unwrap.doFinal(keyBytes)
        val decrypt = Cipher.getInstance("AES/GCM/NoPadding")
        decrypt.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesBytes, "AES"), GCMParameterSpec(128, iv))
        val payload = JSONObject(String(decrypt.doFinal(ciphertext), Charsets.UTF_8))
        val kind = SourceKind.valueOf(payload.getString("kind"))
        return Source(
            name = payload.optString("name").trim().ifBlank { "Mi proveedor" },
            kind = kind,
            url = payload.optString("url").trim(),
            username = payload.optString("username").trim().takeIf { it.isNotEmpty() },
            password = payload.optString("password").takeIf { it.isNotEmpty() },
            macAddress = payload.optString("macAddress").trim().takeIf { it.isNotEmpty() },
            epgUrl = payload.optString("epgUrl").trim().takeIf { it.isNotEmpty() },
        )
    }

    suspend fun enroll(code: String, label: String): ResultState = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext ResultState(false, "El panel remoto no está configurado en esta compilación.")
        if (!code.filterNot(Char::isWhitespace).matches(Regex("\\d{8}"))) {
            return@withContext ResultState(false, "Escribe el código de 8 dígitos del panel.")
        }
        try {
            val publicKey = deviceKeyPair().public.encoded
            val response = request(
                "device-enroll", "POST", body = JSONObject()
                    .put("code", code.filterNot(Char::isWhitespace))
                    .put("label", label.trim().ifBlank { Build.MODEL })
                    .put("brand", Build.MANUFACTURER.take(80))
                    .put("model", Build.MODEL.take(120))
                    .put("appVersion", BuildConfig.VERSION_NAME)
                    .put("publicKey", Base64.encodeToString(publicKey, Base64.NO_WRAP)),
            )
            val returnedId = response.getString("deviceId")
            val token = response.getString("deviceToken")
            saveDeviceToken(token)
            prefs.edit().putString(KEY_DEVICE_ID, returnedId).apply()
            RemoteControlWorker.schedule(app)
            RemoteControlWorker.syncNow(app)
            ResultState(true, "Televisor vinculado al panel.")
        } catch (error: Exception) {
            ResultState(false, error.message ?: "No se pudo vincular el televisor.")
        }
    }

    suspend fun poll(): ResultState = POLL_MUTEX.withLock {
        withContext(Dispatchers.IO) {
        val token = readDeviceToken() ?: return@withContext ResultState(true, "")
        if (!isConfigured) return@withContext ResultState(false, "El panel remoto no está configurado.")
        try {
            val sources = graph.sourceRepository.all()
            val sourceArray = JSONArray().apply {
                sources.forEach { source ->
                    put(JSONObject().put("id", source.id).put("name", source.name).put("kind", source.kind.name))
                }
            }
            val heartbeat = request(
                "device-heartbeat", "POST", token,
                JSONObject().put("appVersion", BuildConfig.VERSION_NAME).put("sources", sourceArray),
            )
            if (heartbeat.optBoolean("revoked")) {
                sources.forEach { source -> runCatching { graph.catalogRepository.deleteSource(source.id) } }
                clearIdentity()
                return@withContext ResultState(false, "El administrador revocó este televisor y se quitaron sus fuentes IPTV.")
            }

            val response = request("device-pull", "GET", token = token)
            if (response.optBoolean("revoked")) {
                sources.forEach { source -> runCatching { graph.catalogRepository.deleteSource(source.id) } }
                clearIdentity()
                return@withContext ResultState(false, "El administrador revocó este televisor y se quitaron sus fuentes IPTV.")
            }
            val commands = response.optJSONArray("commands") ?: JSONArray()
            var anyApplied = false
            for (index in 0 until commands.length()) {
                val command = commands.optJSONObject(index) ?: continue
                val commandId = command.optString("id")
                val applied = runCatching {
                    applyCredentialCommand(command.getJSONObject("encrypted_payload"))
                }.getOrDefault(false)
                if (applied) anyApplied = true
                runCatching {
                    request(
                        "device-ack", "POST", token,
                        JSONObject().put("commandId", commandId).put("ok", applied),
                    )
                }
            }
            if (anyApplied) {
                val updatedSources = JSONArray().apply {
                    graph.sourceRepository.all().forEach { source ->
                        put(JSONObject().put("id", source.id).put("name", source.name).put("kind", source.kind.name))
                    }
                }
                runCatching {
                    request(
                        "device-heartbeat", "POST", token,
                        JSONObject().put("appVersion", BuildConfig.VERSION_NAME).put("sources", updatedSources),
                    )
                }
            }
            ResultState(true, "")
        } catch (error: Exception) {
            ResultState(false, error.message ?: "No se pudo contactar el panel remoto.")
        }
        }
    }

    /** Immediately notifies the control panel that the TV logged out of all IPTV providers. */
    suspend fun notifyLogout(): ResultState = withContext(Dispatchers.IO) {
        val token = readDeviceToken() ?: return@withContext ResultState(true, "")
        if (!isConfigured) return@withContext ResultState(true, "")
        runCatching {
            request(
                "device-heartbeat", "POST", token,
                JSONObject().put("appVersion", BuildConfig.VERSION_NAME).put("sources", JSONArray()),
            )
            ResultState(true, "")
        }.getOrElse { ResultState(false, it.message.orEmpty()) }
    }

    fun unlink() {
        clearIdentity()
    }

    private suspend fun applyCredentialCommand(envelope: JSONObject): Boolean {
        val encryptedSourceId = envelope.getLong("sourceId")
        val keyBytes = decodeBase64(envelope.getString("wrappedKey"))
        val iv = decodeBase64(envelope.getString("iv"))
        val ciphertext = decodeBase64(envelope.getString("ciphertext"))
        val privateKey = deviceKeyPair().private
        val unwrap = Cipher.getInstance("RSA/ECB/OAEPPadding")
        unwrap.init(
            Cipher.DECRYPT_MODE,
            privateKey,
            OAEPParameterSpec("SHA-1", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT),
        )
        val aesBytes = unwrap.doFinal(keyBytes)
        val decrypt = Cipher.getInstance("AES/GCM/NoPadding")
        decrypt.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesBytes, "AES"), GCMParameterSpec(128, iv))
        val payload = JSONObject(String(decrypt.doFinal(ciphertext), Charsets.UTF_8))
        val sourceId = payload.getLong("sourceId")
        if (sourceId != encryptedSourceId) return false
        val original = graph.sourceRepository.byId(sourceId) ?: return false
        val newUrl = payload.optString("url").trim()
        if (newUrl.isBlank()) return false
        val targetKind = runCatching {
            SourceKind.valueOf(payload.optString("kind").trim().uppercase())
        }.getOrDefault(original.kind)
        val candidate = when (targetKind) {
            SourceKind.XTREAM -> original.copy(
                kind = SourceKind.XTREAM,
                url = SourceRepository.normaliseUrl(newUrl, SourceKind.XTREAM),
                username = payload.optString("username").trim(),
                password = payload.optString("password"),
                macAddress = null,
            )
            SourceKind.M3U -> original.copy(
                kind = SourceKind.M3U,
                url = newUrl,
                username = null,
                password = null,
                macAddress = null,
            )
            SourceKind.STALKER -> original.copy(
                kind = SourceKind.STALKER,
                url = SourceRepository.normaliseUrl(newUrl, SourceKind.STALKER),
                username = null,
                password = null,
                macAddress = payload.optString("macAddress").trim(),
            )
        }
        if (candidate.url.isBlank()) return false
        if (candidate.kind != SourceKind.M3U) {
            val authentication = graph.sourceRepository.test(candidate)
            if (authentication.isFailure) return false
        }
        val now = System.currentTimeMillis()
        graph.sourceRepository.save(candidate)
        graph.catalogRepository.clearCatalogue(candidate.id)
        return when (graph.catalogRepository.syncLive(candidate, now)) {
            is CatalogRepository.SyncResult.Success -> {
                runCatching { graph.catalogRepository.syncVod(candidate, now) }
                true
            }
            is CatalogRepository.SyncResult.Failed -> {
                graph.sourceRepository.save(original)
                runCatching { graph.catalogRepository.syncLive(original, System.currentTimeMillis()) }
                false
            }
        }
    }

    private fun request(
        function: String,
        method: String,
        token: String? = null,
        body: JSONObject? = null,
    ): JSONObject {
        val builder = Request.Builder()
            .url("$baseUrl/functions/v1/$function")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer ${token ?: anonKey}")
            .header("Accept", "application/json")
        if (body != null) {
            builder.header("Content-Type", "application/json")
                .method(method, body.toString().toRequestBody(JSON_MEDIA_TYPE))
        } else {
            builder.method(method, null)
        }
        graph.httpClient.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
            if (!response.isSuccessful) throw IllegalStateException(
                json.optString("error").ifBlank { "Error del panel (${response.code})." },
            )
            return json
        }
    }

    private fun deviceKeyPair(): KeyPair {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = store.getEntry(RSA_ALIAS, null) as? KeyStore.PrivateKeyEntry
        if (existing != null) return KeyPair(existing.certificate.publicKey, existing.privateKey)
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEYSTORE)
        generator.initialize(
            KeyGenParameterSpec.Builder(RSA_ALIAS, KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA1)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                .build(),
        )
        return generator.generateKeyPair()
    }

    private fun saveDeviceToken(token: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateStorageKey())
        prefs.edit()
            .putString(KEY_TOKEN_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(KEY_TOKEN_CIPHER, Base64.encodeToString(cipher.doFinal(token.toByteArray()), Base64.NO_WRAP))
            .apply()
    }

    private fun readDeviceToken(): String? = runCatching {
        val iv = prefs.getString(KEY_TOKEN_IV, null) ?: return null
        val ciphertext = prefs.getString(KEY_TOKEN_CIPHER, null) ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateStorageKey(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        String(cipher.doFinal(Base64.decode(ciphertext, Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrNull()

    private fun getOrCreateStorageKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(AES_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(AES_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun clearIdentity() {
        prefs.edit().remove(KEY_DEVICE_ID).remove(KEY_TOKEN_IV).remove(KEY_TOKEN_CIPHER).apply()
        runCatching {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(RSA_ALIAS)
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(AES_ALIAS)
        }
    }

    private fun decodeBase64(value: String): ByteArray = Base64.decode(value, Base64.DEFAULT)

    companion object {
        private val POLL_MUTEX = Mutex()
        private const val PREFS = "opentv_remote_control"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_TOKEN_IV = "device_token_iv"
        private const val KEY_TOKEN_CIPHER = "device_token_cipher"
        private const val RSA_ALIAS = "app.opentv.remote-control.rsa"
        private const val AES_ALIAS = "app.opentv.remote-control.token"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
