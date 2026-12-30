package life.zerotrust.dev

class ClientPreferences(private val read:(String)->String?,private val write:(String,String)->Unit) {
    var hideScreen:Boolean
        get()=read("hideScreen")!="false"
        set(value){write("hideScreen",value.toString())}
    var palette:Int
        get()=ThemePalette.index(read("paletteV2")?.toIntOrNull() ?: 0)
        set(value){write("paletteV2",ThemePalette.index(value).toString())}
}
