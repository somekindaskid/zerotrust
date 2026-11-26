package life.zerotrust.dev

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.io.File
import java.security.MessageDigest
import org.json.JSONObject

/** Preliminary local metadata check only; Android's installer must still verify the actual APK. */
object UpdateCheck {
    private const val MAX_APK=200L*1024*1024
    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> {
        val signatures=if(Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners else info.signatures
        return requireNotNull(signatures).map { it.toCharsString() }.toSet().also { require(it.isNotEmpty()) }
    }
    @Suppress("DEPRECATION")
    private fun version(info: PackageInfo): Long =
        if(Build.VERSION.SDK_INT>=28) info.longVersionCode else info.versionCode.toLong()

    private fun readSmall(context:Context,uri:Uri,limit:Int):String {
        require(uri.scheme=="content")
        return requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            val out=java.io.ByteArrayOutputStream(); val buf=ByteArray(4096)
            while(true) {
                val n=input.read(buf); if(n<0) break
                require(n>0 && out.size()+n<=limit); out.write(buf,0,n)
            }
            out.toString("UTF-8")
        }
    }
    data class Proof(val release:ReleaseProof.Release,val signature:String,val publicPem:String)
    fun loadProof(context:Context,manifest:Uri,publicKey:Uri):Proof {
        val envelope=JSONObject(readSmall(context,manifest,16384))
        require(envelope.keys().asSequence().toSet()==setOf("release","signature"))
        val release=envelope.getJSONObject("release")
        require(release.keys().asSequence().toSet()==setOf("schema","version","platform","sha256","size","commit"))
        require(release.getInt("schema")==1)
        val proof=ReleaseProof.Release(release.getString("version"),release.getString("platform"),release.getString("sha256"),release.getLong("size"),release.getString("commit"))
        return Proof(proof,envelope.getString("signature"),readSmall(context,publicKey,4096))
    }

    @Suppress("DEPRECATION")
    fun check(context: Context,uri: Uri,proof:Proof?=null): Long {
        require(uri.scheme=="content")
        val file=File.createTempFile("zt-update-check-",".apk",context.cacheDir)
        try {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                file.outputStream().use { out ->
                    val buffer=ByteArray(64*1024); var total=0L
                    while(true) {
                        val n=input.read(buffer)
                        if(n<0)break
                        require(n>0)
                        total+=n; require(total<=MAX_APK)
                        out.write(buffer,0,n)
                    }
                }
            }
            if(proof!=null) {
                val digest=MessageDigest.getInstance("SHA-256")
                file.inputStream().use { input ->
                    val buf=ByteArray(65536)
                    while(true) { val n=input.read(buf); if(n<0) break; require(n>0); digest.update(buf,0,n) }
                }
                val hex=digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                ReleaseProof.verify(proof.release,proof.signature,proof.publicPem,hex,file.length())
            }
            val flags=if(Build.VERSION.SDK_INT>=28)PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
            val pm=context.packageManager
            val installed=pm.getPackageInfo(context.packageName,flags)
            val proposed=requireNotNull(pm.getPackageArchiveInfo(file.absolutePath,flags))
            require(proposed.packageName==context.packageName)
            require(signers(proposed)==signers(installed))
            require(version(proposed)>version(installed))
            return version(proposed)
        } finally { file.delete() }
    }
}
