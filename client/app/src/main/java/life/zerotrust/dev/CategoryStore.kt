package life.zerotrust.dev

import android.content.Context
import android.util.AtomicFile
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Local organization only, encrypted with a separate platform key and pairing-bound AAD. */
class CategoryStore(context:Context){
    private val file=AtomicFile(File(context.noBackupFilesDir,"categories-v1"))
    private fun key(create:Boolean):SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (store.getKey("zerotrust.categories.v1",null) as? SecretKey)?.let{return it}
        check(create&&!file.baseFile.exists()&&!File(file.baseFile.path+".bak").exists()&&!File(file.baseFile.path+".new").exists()){"Category key unavailable"}
        return KeyGenerator.getInstance("AES","AndroidKeyStore").run{
            init(KeyGenParameterSpec.Builder("zerotrust.categories.v1",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());generateKey()
        }
    }
    private fun aad(binding:String)=("zerotrust-local-categories-v1\n"+binding).toByteArray(Charsets.UTF_8)
    fun load(binding:String):CategoryIndex {
        val blob=try{file.openRead().use{input->val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192);while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=1024*1024+64);out.write(buffer,0,n)};out.toByteArray()}}catch(e:java.io.FileNotFoundException){return CategoryIndex()}
        require(blob.size>=28)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,blob.copyOfRange(0,12)));updateAAD(aad(binding))}
        val plain=cipher.doFinal(blob,12,blob.size-12)
        return try{CategoryIndex.decode(plain)}finally{plain.fill(0)}
    }
    fun save(index:CategoryIndex,binding:String){
        val plain=index.encode()
        val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,key(true));updateAAD(aad(binding))}
        val blob=try{cipher.iv+cipher.doFinal(plain)}finally{plain.fill(0)}
        val output=file.startWrite();try{output.write(blob);file.finishWrite(output)}catch(e:Exception){file.failWrite(output);throw e}
    }
    fun forget(){file.delete();KeyStore.getInstance("AndroidKeyStore").apply{load(null)}.deleteEntry("zerotrust.categories.v1")}
}
