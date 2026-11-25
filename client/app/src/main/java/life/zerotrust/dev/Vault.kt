package life.zerotrust.dev

import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object Vault {
    const val MAX_FILE = 8 * 1024 * 1024
    private val rng = SecureRandom()
    private val kinds = setOf("ZT01","ZT02","ZT03","ZT04")
    fun kind(blob: ByteArray): String {
        require(blob.size >= 4)
        return blob.copyOfRange(0,4).toString(Charsets.US_ASCII).also { require(it in kinds) }
    }
    private fun random(n: Int) = ByteArray(n).also(rng::nextBytes)
    fun newKey(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(random(32))
    fun key(text: String): ByteArray {
        require(text.matches(Regex("[A-Za-z0-9_-]{43}"))) { "Expected a 32-byte recovery key" }
        return Base64.getUrlDecoder().decode(text).also { require(it.size == 32) }
    }
    fun newId() = random(16).joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun cipher(mode: Int, key: ByteArray, id: String, nonce: ByteArray, kind: String): Cipher {
        require(key.size == 32 && id.matches(Regex("[a-f0-9]{32}")) && nonce.size == 12)
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            require(kind in kinds)
            updateAAD(("zerotrust-dev-v" + kind.last() + ":" + id).toByteArray(Charsets.US_ASCII))
        }
    }
    fun seal(key: ByteArray, id: String, name: String, data: ByteArray): ByteArray = sealObject(key,id,name,data,"ZT01")
    fun sealSnapshot(key: ByteArray, id: String, name: String, data: ByteArray): ByteArray = sealObject(key,id,name,data,"ZT02")
    fun sealChunk(key: ByteArray, id: String, name: String, data: ByteArray): ByteArray = sealObject(key,id,name,data,"ZT03")
    fun sealManifest(key: ByteArray, id: String, name: String, data: ByteArray): ByteArray = sealObject(key,id,name,data,"ZT04")
    private fun sealObject(key: ByteArray, id: String, name: String, data: ByteArray, kind: String): ByteArray {
        val encoded = name.toByteArray(Charsets.UTF_8)
        require(encoded.size in 1..4096 && data.size <= MAX_FILE)
        val plain = ByteBuffer.allocate(4 + encoded.size + data.size).putInt(encoded.size).put(encoded).put(data).array()
        val nonce = random(12)
        return try { kind.toByteArray(Charsets.US_ASCII) + nonce + cipher(Cipher.ENCRYPT_MODE, key, id, nonce, kind).doFinal(plain) }
        finally { plain.fill(0) }
    }
    data class Opened(val name: String, val data: ByteArray)
    fun open(key: ByteArray, id: String, blob: ByteArray): Opened {
        require(blob.size in 37..(MAX_FILE + 8192))
        val kind = kind(blob)
        val plain = cipher(Cipher.DECRYPT_MODE, key, id, blob.copyOfRange(4, 16), kind).doFinal(blob, 16, blob.size - 16)
        try {
            val b = ByteBuffer.wrap(plain); require(b.remaining() >= 4)
            val n = b.int; require(n in 1..4096 && n <= b.remaining() && b.remaining() - n <= MAX_FILE)
            val name = ByteArray(n).also { b.get(it) }.toString(Charsets.UTF_8)
            val safe = name.replace(Regex("[\\\\/\\p{Cntrl}]"), "_").take(160).let { if (it.isBlank() || it == "." || it == "..") "restored-file" else it }
            return Opened(safe, ByteArray(b.remaining()).also { b.get(it) })
        } finally { plain.fill(0) }
    }
}
