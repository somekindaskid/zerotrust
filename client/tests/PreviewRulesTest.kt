package life.zerotrust.dev
fun main(){
    check(PreviewRules.kind("notes.TXT")==PreviewRules.Kind.TEXT)
    check(PreviewRules.kind("archive.zip")==PreviewRules.Kind.ZIP)
    check(PreviewRules.kind("photo.png")==PreviewRules.Kind.IMAGE)
    check(PreviewRules.kind("movie.mp4")==PreviewRules.Kind.VIDEO)
    check(PreviewRules.kind("opaque.bin")==PreviewRules.Kind.UNSUPPORTED)
    check(PreviewRules.zipPath("folder/note.txt")=="folder/note.txt")
    for(bad in listOf("../bad","/absolute","folder/../bad","C:/bad","folder\\bad","folder//bad","./bad","\u0000bad"))check(runCatching{PreviewRules.zipPath(bad)}.isFailure)
    println("PASS: preview type routing and unsafe ZIP path rejection")
}
