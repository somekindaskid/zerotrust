package life.zerotrust.dev

/** Strict bounded local transfer format; never interpret arbitrary URLs as pairing codes. */
object PairingCode {
    class InvalidCode: IllegalArgumentException()
    class Details(val endpoint: String, val device: String, val token: String)
    fun parse(text: String): Details {
        if (text.length !in 1..640 || text.any { it != '\n' && it.code !in 33..126 }) throw InvalidCode()
        val parts = text.split('\n')
        if (parts.size != 4 || parts[0] != "zerotrust-pair-v1") throw InvalidCode()
        val endpoint = try { ServerEndpoint.normalize(parts[1]) } catch (_: Exception) { throw InvalidCode() }
        if (endpoint != parts[1] || !parts[2].matches(Regex("[a-f0-9]{32}")) || !parts[3].matches(Regex("[A-Za-z0-9_-]{43}"))) throw InvalidCode()
        return Details(endpoint,parts[2],parts[3])
    }
}
