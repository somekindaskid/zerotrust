package life.zerotrust.dev

fun main(){
 val index=CategoryIndex();index.add("Documents");index.add("Photos")
 val id="file:"+"a".repeat(32)
 index.assign(id,"Documents")
 val reopened=CategoryIndex.decode(index.encode())
 check(reopened.categories==index.categories&&reopened.assignments==index.assignments)
 for(name in listOf("documents","","../bad","bad/name","All files","Uncategorized","x".repeat(41)))check(runCatching{index.add(name)}.isFailure)
 check(runCatching{index.assign(id,"Missing")}.isFailure)
 check(runCatching{index.assign("../bad","Photos")}.isFailure)
 reopened.remove("Documents");check(reopened.assignments.isEmpty()&&"Photos" in reopened.categories)
 check(runCatching{CategoryIndex.decode(index.encode().dropLast(1).toByteArray())}.isFailure)
 check(runCatching{CategoryIndex.decode(index.encode()+byteArrayOf(1))}.isFailure)
 repeat(28){index.add("Category $it")};check(runCatching{index.add("Overflow")}.isFailure)
 println("PASS: category round trip, duplicate/invalid/bounded names, assignment validation, removal without file deletion and malformed record rejection")
}
