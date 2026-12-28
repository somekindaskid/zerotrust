package life.zerotrust.dev

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Local convenience copy only. No backup/transfer, no server access, no software fallback. */
class RecoveryKeyStore(private val context:Context) {
    private val file=AtomicFile(File(context.noBackupFilesDir,"recovery-key-v1"))
    private val alias="zerotrust.recovery.auth.v1"
    private fun store()=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    fun exists()=file.baseFile.exists()
    fun supported()=context.getSystemService(KeyguardManager::class.java).isDeviceSecure
    private fun key(create:Boolean):SecretKey {
        val ks=store()
        (ks.getKey(alias,null) as? SecretKey)?.let { return it }
        check(create && !exists()) { "Stored recovery key unavailable" }
        check(supported()) { "Set a secure device screen lock first" }
        return KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            val spec=KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true)
            if(Build.VERSION.SDK_INT>=30) spec.setUserAuthenticationParameters(30,KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
            else spec.setUserAuthenticationValidityDurationSeconds(30)
            init(spec.build()); generateKey()
        }
    }
    fun save(bytes:ByteArray,binding:String) {
        require(bytes.size==32); check(!exists()) { "Remove the old stored key explicitly first" }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key(true)); cipher.updateAAD(binding.toByteArray(Charsets.UTF_8))
        val blob=cipher.iv+cipher.doFinal(bytes)
        val output=file.startWrite()
        try { output.write(blob); file.finishWrite(output) } catch(e:Exception) { file.failWrite(output); throw e }
    }
    fun load(binding:String):ByteArray {
        val blob=file.openRead().use { input -> val data=input.readNBytesCompat(61); require(data.size==60); data }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,blob.copyOfRange(0,12)))
        cipher.updateAAD(binding.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(blob,12,blob.size-12).also { require(it.size==32) }
    }
    fun forget() { file.delete(); store().deleteEntry(alias) }
    private fun java.io.InputStream.readNBytesCompat(limit:Int):ByteArray {
        val out=java.io.ByteArrayOutputStream()
        repeat(limit) { val b=read(); if(b<0) return out.toByteArray(); out.write(b) }
        return out.toByteArray()
    }
}
