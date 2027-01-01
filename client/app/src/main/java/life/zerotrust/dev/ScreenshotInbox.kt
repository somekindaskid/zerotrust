package life.zerotrust.dev

import android.content.Context
import java.io.File

/** One private owner-triggered pending image. No gallery export or external path input. */
object ScreenshotInbox {
    const val MAX_AGE=10*60*1000L
    fun expired(created:Long,now:Long)=created<=0||now<created||now-created>MAX_AGE
    fun file(context:Context)=File(context.noBackupFilesDir,"pending-screenshot.png")
    fun pending(context:Context):File? {
        val file=file(context)
        if(!file.exists())return null
        if(expired(file.lastModified(),System.currentTimeMillis())){file.delete();return null}
        return file
    }
    fun discard(context:Context){file(context).delete()}
}
