package life.zerotrust.dev

import java.net.URI
import java.util.Locale

object Endpoint {
    const val LOCAL="http://127.0.0.1:8787"
    fun normalize(value: String, allowLocal: Boolean = false): String {
        val text=value.trim()
        if(allowLocal && text==LOCAL) return LOCAL
        require(text.length in 1..512)
        val uri=URI(text)
        require(uri.scheme.equals("https",ignoreCase=true))
        require(uri.rawUserInfo==null && uri.rawQuery==null && uri.rawFragment==null)
        require(uri.rawPath.isNullOrEmpty() || uri.rawPath=="/")
        val host=requireNotNull(uri.host).lowercase(Locale.ROOT)
        require(host.isNotBlank() && !host.contains('%'))
        require(uri.port==-1 || uri.port in 1..65535)
        val port=if(uri.port==-1 || uri.port==443) "" else ":${uri.port}"
        val authority=if(host.contains(':')&&!host.startsWith("[")) "[$host]" else host
        return "https://$authority$port"
    }
}
