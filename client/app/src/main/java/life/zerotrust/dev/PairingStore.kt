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

/** Development credentials bound to their verified endpoint; never stores the recovery key. */
class PairingStore(context: Context) {
    data class Credentials(val device: String, val token: String, val endpoint: String = ServerEndpoint.LOCAL)
    private val prefs = context.getSharedPreferences("local_pairing_v1", Context.MODE_PRIVATE)
    private val alias = "zerotrust.local_pairing.v1"
    private val aad = "zerotrust-local-usb-v1".toByteArray(Charsets.US_ASCII)
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    fun exists() = prefs.contains("sealed")
    private fun key(create: Boolean): SecretKey {
        val ks = store()
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create && !exists()) { "Saved pairing cannot be opened" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build())
            generateKey()
        }
    }
    private fun validate(c: Credentials) {
        require(c.device.matches(Regex("[a-f0-9]{32}")) && c.token.matches(Regex("[A-Za-z0-9_-]{43}")))
        require(ServerEndpoint.normalize(c.endpoint)==c.endpoint)
    }
    fun save(c: Credentials) {
        validate(c)
        check(!exists()) { "Forget the saved pairing first" }
        val plain = (c.device + ":" + c.token + ":" + c.endpoint).toByteArray(Charsets.US_ASCII)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key(true))
            cipher.updateAAD(aad)
            val sealed = cipher.iv + cipher.doFinal(plain)
            check(cipher.iv.size == 12)
            check(prefs.edit().putString("sealed", Base64.getEncoder().encodeToString(sealed)).commit())
        } finally { plain.fill(0) }
    }
    fun load(): Credentials? {
        val encoded = prefs.getString("sealed", null) ?: return null
        val blob = Base64.getDecoder().decode(encoded)
        require(blob.size in (12 + 76 + 16)..(12 + 76 + 1 + 512 + 16))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, blob.copyOfRange(0,12)))
        cipher.updateAAD(aad)
        val plain = cipher.doFinal(blob,12,blob.size-12)
        try {
            val parts = plain.toString(Charsets.US_ASCII).split(":",limit=3)
            require(parts.size in 2..3)
            return Credentials(parts[0],parts[1],parts.getOrElse(2){ServerEndpoint.LOCAL}).also { validate(it) }
        } finally { plain.fill(0) }
    }
    fun forget() {
        // Remove ciphertext before deleting the key. A lost key must never trigger silent re-enrolment.
        check(prefs.edit().remove("sealed").commit())
        store().deleteEntry(alias)
    }
}
