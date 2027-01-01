package life.zerotrust.dev

object RecoveryRecord {
    private val header=byteArrayOf(90,84,82,75,2)
    data class Sealed(val iv:ByteArray,val ciphertext:ByteArray)
    fun encode(iv:ByteArray,ciphertext:ByteArray):ByteArray {
        require(iv.size==12 && ciphertext.size==48)
        return header+iv+ciphertext
    }
    fun decode(bytes:ByteArray):Sealed {
        require(bytes.size==65 && bytes.copyOfRange(0,5).contentEquals(header)) { "Invalid local recovery record; use your separately saved original key" }
        return Sealed(bytes.copyOfRange(5,17),bytes.copyOfRange(17,65))
    }
    fun context(binding:String)=("zerotrust-local-recovery-v2\n"+binding).toByteArray(Charsets.UTF_8)
}
