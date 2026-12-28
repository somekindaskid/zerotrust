package life.zerotrust.dev

object ThemePalette {
    val names=arrayOf("Lavender dusk","Mint aurora","Ocean blue","Rose ember")
    val accents=intArrayOf(0xffc6b8f4.toInt(),0xffa4e6ca.toInt(),0xffa9d2ff.toInt(),0xffffb9ca.toInt())
    fun index(value:Int)=value.coerceIn(0,accents.lastIndex)
}
