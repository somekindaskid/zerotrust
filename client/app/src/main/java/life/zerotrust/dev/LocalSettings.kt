package life.zerotrust.dev

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/** Explicit opt-in local storage. Never shared with the backup server. */
class LocalSettings(context: Context) {
    data class Values(val device: String, val token: String, val recovery: String, val endpoint: String = Endpoint.LOCAL) {
        init {
            require(device.matches(Regex("[a-f0-9]{32}")))
            require(token.matches(Regex("[A-Za-z0-9_-]{43}")))
            Vault.key(recovery).fill(0)
            require(Endpoint.normalize(endpoint,true)==endpoint)
        }
    }
    private val prefs = context.getSharedPreferences("zt_local_settings_v1", Context.MODE_PRIVATE)
    private val alias = "zerotrust.dev.local.settings.v1"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun key(create: Boolean): SecretKey {
        val existing = store().getKey(alias, null)
        if (existing != null) return existing as SecretKey
        check(create) { "Local encryption key is unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build())
            generateKey()
        }
    }
    fun save(values: Values) {
        val plain = JSONObject().put("device",values.device).put("token",values.token)
            .put("recovery",values.recovery).put("endpoint",values.endpoint).toString().toByteArray(Charsets.UTF_8)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE,key(true))
            cipher.updateAAD("zerotrust-local-settings-v1".toByteArray(Charsets.US_ASCII))
            val iv = cipher.iv
            require(iv.size == 12)
            val encoded = Base64.getEncoder().encodeToString(iv + cipher.doFinal(plain))
            check(prefs.edit().putString("sealed",encoded).commit()) { "Settings write failed" }
        } finally { plain.fill(0) }
    }
    fun load(): Values {
        val encoded = requireNotNull(prefs.getString("sealed",null)) { "No saved settings" }
        require(encoded.length <= 4096)
        val bytes = Base64.getDecoder().decode(encoded)
        require(bytes.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,bytes.copyOfRange(0,12)))
        cipher.updateAAD("zerotrust-local-settings-v1".toByteArray(Charsets.US_ASCII))
        val plain = cipher.doFinal(bytes,12,bytes.size-12)
        try {
            val obj = JSONObject(plain.toString(Charsets.UTF_8))
            return Values(obj.getString("device"),obj.getString("token"),obj.getString("recovery"),obj.optString("endpoint",Endpoint.LOCAL))
        } finally { plain.fill(0) }
    }
    fun clear() {
        store().deleteEntry(alias)
        check(prefs.edit().remove("sealed").commit()) { "Settings clear failed" }
    }
}
