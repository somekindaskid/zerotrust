package life.zerotrust.dev

object PreviewRules {
    enum class Kind{TEXT,ZIP,IMAGE,VIDEO,UNSUPPORTED}
    fun kind(name:String)=when(name.substringAfterLast('.',"").lowercase(java.util.Locale.ROOT)){
        "txt","md","json","csv","log","xml","yaml","yml","kt","js","css","html"->Kind.TEXT
        "zip"->Kind.ZIP
        "png","jpg","jpeg","webp","gif","bmp"->Kind.IMAGE
        "mp4","webm","mkv","3gp","m4v"->Kind.VIDEO
        else->Kind.UNSUPPORTED
    }
    fun zipPath(name:String):String {
        require(name.length in 1..2048 && !name.startsWith('/') && !name.contains('\\') && name.none{it.code<32})
        val path=name.removeSuffix("/")
        require(path.split('/').all{it.isNotBlank()&&it!="."&&it!=".."&&!it.contains(':')})
        return path
    }
}
