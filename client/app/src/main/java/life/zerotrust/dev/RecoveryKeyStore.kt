package life.zerotrust.dev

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

/** Authentication-per-operation biometric wrapping; never downgrades old records or regenerates lost keys. */
class RecoveryKeyStore(context:Context) {
    // Keep the old path so an old convenience copy cannot be silently replaced.
    private val file=AtomicFile(File(context.noBackupFilesDir,"recovery-key-v1"))
    private val alias="zerotrust.recovery.biometric.v2"
    private fun store()=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    fun exists()=file.baseFile.exists() || File(file.baseFile.path+".bak").exists() || File(file.baseFile.path+".new").exists()
    fun supported()=Build.VERSION.SDK_INT>=28
    private fun key(create:Boolean):SecretKey {
        val ks=store()
        (ks.getKey(alias,null) as? SecretKey)?.let{return it}
        check(create && !exists()) { "Stored wrapping key unavailable; remove local copy explicitly and re-enter original recovery key" }
        check(supported())
        return KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            val spec=KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true)
            if(Build.VERSION.SDK_INT>=30) spec.setUserAuthenticationParameters(0,KeyProperties.AUTH_BIOMETRIC_STRONG)
            else spec.setUserAuthenticationValidityDurationSeconds(-1)
            init(spec.build()); generateKey()
        }
    }
    fun prepareSave():Cipher {
        check(!exists()) { "Remove old local copy explicitly first" }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE,key(true))
        }
    }
    fun finishSave(cipher:Cipher,bytes:ByteArray,binding:String) {
        check(!exists());require(bytes.size==32)
        // KeyMint authorizes updateAAD as well as doFinal: both must follow CryptoObject authentication.
        cipher.updateAAD(RecoveryRecord.context(binding))
        val record=RecoveryRecord.encode(cipher.iv,cipher.doFinal(bytes))
        val output=file.startWrite()
        try{output.write(record);file.finishWrite(output)}catch(e:Exception){file.failWrite(output);throw e}
    }
    fun prepareLoad():Pair<Cipher,ByteArray> {
        val blob=file.openRead().use { input ->
            val out=java.io.ByteArrayOutputStream()
            repeat(66) {val b=input.read();if(b>=0)out.write(b)}
            out.toByteArray()
        }
        val record=RecoveryRecord.decode(blob)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,record.iv))
        }
        return cipher to record.ciphertext
    }
    fun finishLoad(cipher:Cipher,sealed:ByteArray,binding:String):ByteArray {
        require(sealed.size==48)
        cipher.updateAAD(RecoveryRecord.context(binding))
        return cipher.doFinal(sealed).also { require(it.size==32) }
    }
    fun forget() {
        file.delete();val ks=store();ks.deleteEntry(alias);ks.deleteEntry("zerotrust.recovery.auth.v1")
    }
}
