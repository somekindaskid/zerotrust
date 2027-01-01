package life.zerotrust.dev

fun main() {
    val lock=AppLockState()
    check(lock.locked)
    val first=lock.generation
    lock.lock();check(!lock.unlock(first) && lock.locked)
    check(lock.unlock(lock.generation) && !lock.locked)
    lock.lock();check(lock.locked)
    // App auth state has no reference to recovery bytes, Cipher, or a keystore alias.
    val values=mutableMapOf<String,String>()
    fun prefs()=ClientPreferences({values[it]},{k,v->values[k]=v})
    check(prefs().hideScreen);prefs().hideScreen=false;check(!prefs().hideScreen)
    prefs().hideScreen=true;check(prefs().hideScreen)
    prefs().palette=2;check(prefs().palette==2);values["paletteV2"]="999";check(prefs().palette==0)
    values["paletteV2"]="invalid";check(prefs().palette==0)
    for(size in listOf(0,1,60,64,66,1000))check(runCatching{RecoveryRecord.decode(ByteArray(size))}.isFailure)
    check(runCatching{RecoveryRecord.decode(ByteArray(65))}.isFailure)
    val record=RecoveryRecord.encode(ByteArray(12){it.toByte()},ByteArray(48){(it*3).toByte()})
    check(RecoveryRecord.decode(record).ciphertext.size==48)
    check(runCatching{RecoveryRecord.decode(record.copyOf().apply{this[4]=1})}.isFailure)
    check(!RecoveryRecord.context("server-a").contentEquals(RecoveryRecord.context("server-b")))
    for(name in listOf("../bad","bad/name","bad\\name","..","CON.txt","nul","LPT1","bad.","bad ","bad:stream","\u0000"))check(runCatching{LocalTextRules.filename(name)}.isFailure)
    check(LocalTextRules.filename("notes.txt")=="notes.txt")
    check(LocalTextRules.encode("a".repeat(65536)).size==65536)
    check(LocalTextRules.encode("é".repeat(32768)).size==65536)
    check(runCatching{LocalTextRules.encode("é".repeat(32769))}.isFailure)
    check(runCatching{LocalTextRules.encode("a".repeat(65537))}.isFailure)
    println("PASS: malformed/versioned recovery records, stale app-lock callbacks, privacy persistence/defaults, palette persistence and UTF-8/filename boundaries")
}
