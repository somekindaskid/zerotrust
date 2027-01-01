package life.zerotrust.dev

/** Encrypted logical folder catalogue. Reuses existing authenticated Vault format, no plaintext names on host. */
object RemoteFolders {
    data class Loaded(val index:CategoryIndex,val version:String?)
    fun version(blob:ByteArray)="\""+java.security.MessageDigest.getInstance("SHA-256").digest(blob).joinToString(""){"%02x".format(it.toInt()and 255)}+"\""
    fun seal(key:ByteArray,index:CategoryIndex):ByteArray{
        val id=Vault.newId();val plain=index.encode()
        val sealed=try{Vault.seal(key,id,"folder-catalogue-v1",plain)}finally{plain.fill(0)}
        return "ZTC1".toByteArray(Charsets.US_ASCII)+id.toByteArray(Charsets.US_ASCII)+sealed
    }
    fun open(key:ByteArray,blob:ByteArray):CategoryIndex{
        require(blob.size in 73..1048576 && blob.copyOfRange(0,4).toString(Charsets.US_ASCII)=="ZTC1")
        val id=blob.copyOfRange(4,36).toString(Charsets.US_ASCII);require(id.matches(Regex("[a-f0-9]{32}")))
        val opened=Vault.open(key,id,blob.copyOfRange(36,blob.size))
        try{require(opened.name=="folder-catalogue-v1");return CategoryIndex.decode(opened.data)}finally{opened.data.fill(0)}
    }
    fun load(transport:BackupTransport,key:ByteArray):Loaded{
        val blob=try{transport.request("GET",catalogue=true)}catch(e:BackupTransport.HttpFailure){if(e.code==404)return Loaded(CategoryIndex(),null);throw e}
        return try{Loaded(open(key,blob),version(blob))}finally{blob.fill(0)}
    }
    fun save(transport:BackupTransport,key:ByteArray,index:CategoryIndex,expected:String?):String{
        val blob=seal(key,index)
        try{
            transport.request("PUT",payload=blob,catalogue=true,expectedCatalogue=expected)
            val read=transport.request("GET",catalogue=true)
            try{if(!read.contentEquals(blob))throw BackupTransport.InvalidResponse()}finally{read.fill(0)}
            return version(blob)
        }finally{blob.fill(0)}
    }
}
