package life.zerotrust.dev

fun main() {
    val device = "0123456789abcdef0123456789abcdef"
    val token = Vault.newKey()
    val text = "zerotrust-pair-v1\nhttps://backup.example.com\n$device\n$token"
    val details = PairingCode.parse(text)
    check(details.device == device && details.token == token && details.endpoint == "https://backup.example.com")
    for (bad in listOf(text+"\n",text.replace("v1","v2"),text.replace("https://backup.example.com","http://backup.example.com"),text.replace(device,"../bad"),text.replace(token,"short"),text.replace(".com",".com/path"),text.replace(".com",".com?key=x"),text.replace("https://","https://user@"),"x".repeat(641),text.replace("\n","\r\n"))) {
        check(runCatching { PairingCode.parse(bad) }.exceptionOrNull() is PairingCode.InvalidCode)
    }
    check(PairingCode.parse(text.replace("https://backup.example.com",ServerEndpoint.LOCAL)).endpoint==ServerEndpoint.LOCAL)
    println("PASS: pairing code round-trip, endpoint restrictions, bounds and malformed/version rejection")
}
