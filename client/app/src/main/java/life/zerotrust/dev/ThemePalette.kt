package life.zerotrust.dev

object ThemePalette {
    val names=arrayOf("Lavender","Ocean","Grove")
    val accents=intArrayOf(0xffc6b8f4.toInt(),0xffa9d2ff.toInt(),0xffa4e6ba.toInt())
    val surfaces=intArrayOf(0xff24212c.toInt(),0xff1d2831.toInt(),0xff202c25.toInt())
    val backgrounds=intArrayOf(0xff121016.toInt(),0xff0f151c.toInt(),0xff101712.toInt())
    fun index(value:Int)=if(value in accents.indices)value else 0
}
