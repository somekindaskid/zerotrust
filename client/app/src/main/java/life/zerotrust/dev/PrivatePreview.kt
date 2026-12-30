package life.zerotrust.dev

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.widget.*
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.util.zip.ZipFile

/** Local authenticated plaintext only. Never external intents/WebView/remote resources. */
object PrivatePreview {
    fun show(activity:Activity,name:String,file:File,onClosed:()->Unit):android.app.Dialog {
        var bitmap:Bitmap?=null;var video:VideoView?=null
        val content=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(24,16,24,16)}
        val builder=MaterialAlertDialogBuilder(activity).setTitle(name).setView(content).setNegativeButton("Close",null)
        when(PreviewRules.kind(name)){
            PreviewRules.Kind.TEXT->{
                require(file.length()<=1024*1024){"Text preview limit is 1 MiB. Use Restore for larger files."}
                val editor=EditText(activity).apply{setText(file.readText(Charsets.UTF_8));minLines=8;maxLines=16;gravity=Gravity.TOP;isSaveEnabled=false;importantForAutofill=android.view.View.IMPORTANT_FOR_AUTOFILL_NO;filters=arrayOf(android.text.InputFilter.LengthFilter(1024*1024))}
                content.addView(TextView(activity).apply{text="Private scratch editor. Edits are not written to the backup or uploaded."})
                content.addView(editor)
            }
            PreviewRules.Kind.ZIP->{
                val rows=mutableListOf<String>();var declared=0L
                ZipFile(file).use{zip->
                    val entries=zip.entries()
                    while(entries.hasMoreElements()){
                        require(rows.size<1000){"ZIP preview limited to 1000 entries"}
                        val entry=entries.nextElement();val path=PreviewRules.zipPath(entry.name)
                        if(entry.size>0){declared+=entry.size;require(declared<=10L*1024*1024*1024){"ZIP declared size exceeds viewer bound"}}
                        rows.add((if(entry.isDirectory) "▣  " else "▤  ")+path+(if(entry.size>=0) "   ${entry.size} bytes" else ""))
                    }
                }
                content.addView(TextView(activity).apply{text="Archive contents · read-only · no extraction"})
                val list=ListView(activity).apply{adapter=ArrayAdapter(activity,android.R.layout.simple_list_item_1,rows)}
                content.addView(list,LinearLayout.LayoutParams(-1,600))
            }
            PreviewRules.Kind.IMAGE->{
                val options=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(file.path,options)
                require(options.outWidth>0&&options.outHeight>0){"Unsupported image"}
                var sample=1
                while(options.outWidth/sample>2048||options.outHeight/sample>2048)sample*=2
                bitmap=BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply{inSampleSize=sample;inPreferredConfig=Bitmap.Config.ARGB_8888})
                requireNotNull(bitmap){"Cannot decode image"}
                content.addView(ImageView(activity).apply{setImageBitmap(bitmap);adjustViewBounds=true;contentDescription=name},LinearLayout.LayoutParams(-1,650))
            }
            PreviewRules.Kind.VIDEO->{
                video=VideoView(activity).apply{
                    val player=this
                    setVideoURI(Uri.fromFile(file));setMediaController(MediaController(activity).apply{setAnchorView(player)})
                    setOnErrorListener{_,_,_->Toast.makeText(activity,"Video codec unsupported. Restore to use another player.",Toast.LENGTH_LONG).show();true}
                    setOnPreparedListener{it.isLooping=false;seekTo(1)}
                }
                content.addView(video,LinearLayout.LayoutParams(-1,650))
                content.addView(TextView(activity).apply{text="Tap video for local playback controls. No network media requests."})
            }
            PreviewRules.Kind.UNSUPPORTED->content.addView(TextView(activity).apply{text="No built-in viewer for this format. Use Restore to save it to a destination you choose."})
        }
        return builder.create().apply{
            setOnDismissListener{video?.stopPlayback();bitmap?.recycle();content.removeAllViews();file.delete();onClosed()}
            show()
        }
    }
}
