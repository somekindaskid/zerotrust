package life.zerotrust.dev

object LocalTextRules {
    fun filename(name:String):String {
        require(name.isNotBlank() && name!="." && name!=".." && name.length<=160)
        require(name.none{it=='/'||it=='\\'||it in ":*?\"<>|"||it.code<32||it.code==127})
        require(!name.endsWith('.')&&!name.endsWith(' '))
        val base=name.substringBefore('.').uppercase(java.util.Locale.ROOT)
        require(base !in setOf("CON","PRN","AUX","NUL")&&!base.matches(Regex("(COM|LPT)[1-9]")))
        return name
    }
    fun encode(text:String):ByteArray {
        require(text.length<=65536)
        return text.toByteArray(Charsets.UTF_8).also { require(it.size<=65536) {"Text exceeds 64 KiB UTF-8"} }
    }
}
