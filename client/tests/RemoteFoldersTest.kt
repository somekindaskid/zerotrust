package life.zerotrust.dev
fun main(){
 val key=Vault.key(Vault.newKey());val index=CategoryIndex();index.add("Private documents");index.assign("file:"+"a".repeat(32),"Private documents")
 val blob=RemoteFolders.seal(key,index);val restored=RemoteFolders.open(key,blob)
 check(restored.categories==index.categories&&restored.assignments==index.assignments)
 check(!blob.toString(Charsets.ISO_8859_1).contains("Private documents"))
 check(!blob.contentEquals(RemoteFolders.seal(key,index)))
 check(runCatching{RemoteFolders.open(Vault.key(Vault.newKey()),blob)}.isFailure)
 check(runCatching{RemoteFolders.open(key,blob.copyOf().apply{this[lastIndex]=(this[lastIndex].toInt()xor 1).toByte()})}.isFailure)
 key.fill(0);println("PASS: encrypted folder roundtrip, name concealment, randomized encryption and wrong-key/tamper rejection")
}
