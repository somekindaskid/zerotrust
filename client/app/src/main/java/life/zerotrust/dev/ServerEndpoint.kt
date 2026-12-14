package life.zerotrust.dev

import java.net.URI
import java.util.Locale

object ServerEndpoint {
    const val LOCAL = "http://127.0.0.1:8787"
    fun normalize(input: String): String {
        val raw = input.trim()
        require(raw.length in 1..512) { "Enter a server URL" }
        val uri = URI(raw)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val host = uri.host?.lowercase(Locale.ROOT) ?: throw IllegalArgumentException("Enter a valid server hostname or IP")
        require(uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null)
        require(uri.rawPath.isNullOrEmpty() || uri.rawPath == "/")
        require(uri.port == -1 || uri.port in 1..65535)
        if (scheme == "http") {
            require(host == "127.0.0.1" && uri.port == 8787) { "HTTP is only allowed for the local development tunnel" }
            return LOCAL
        }
        require(scheme == "https") { "Use HTTPS for a network server" }
        return URI("https",null,host,if(uri.port==443) -1 else uri.port,null,null,null).toASCIIString()
    }
}
