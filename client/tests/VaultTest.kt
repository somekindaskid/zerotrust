package life.zerotrust.dev

fun main() {
    val key = Vault.key(Vault.newKey()); val id = Vault.newId(); val data = "synthetic sample".toByteArray()
    val blob = Vault.seal(key,id,"notes.txt",data)
    val restored = Vault.open(key,id,blob)
    check(restored.name == "notes.txt" && restored.data.contentEquals(data))
    check(!blob.contentEquals(Vault.seal(key,id,"notes.txt",data)))
    check(runCatching { Vault.open(Vault.key(Vault.newKey()),id,blob) }.isFailure)
    check(runCatching { Vault.open(key,Vault.newId(),blob) }.isFailure)
    blob[blob.lastIndex] = (blob.last().toInt() xor 1).toByte()
    check(runCatching { Vault.open(key,id,blob) }.isFailure)
    val invalid = Vault.seal(key,id,"../bad",data)
    check(!Vault.open(key,id,invalid).name.contains('/'))
    println("Vault checks passed: round trip, randomized encryption, wrong key, wrong ID, tampering, name sanitization")
}
