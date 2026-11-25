package life.zerotrust.dev

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.io.File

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

    @Suppress("DEPRECATION")
    fun check(context: Context,uri: Uri): Long {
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
