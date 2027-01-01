package life.zerotrust.dev

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Existing development object API. No redirects or content keys. */
class BackupTransport(private val endpoint: String, private val device: String, private val token: String) {
    class HttpFailure(val code: Int,val rejectedPairing:Boolean=false): IllegalStateException()
    class InvalidResponse: IllegalStateException()
    init {
        require(ServerEndpoint.normalize(endpoint) == endpoint)
        require(device.matches(Regex("[a-f0-9]{32}")) && token.matches(Regex("[A-Za-z0-9_-]{43}")))
    }
    fun request(method: String, id: String? = null, payload: ByteArray? = null, filePart:String?=null, catalogue:Boolean=false,expectedCatalogue:String?=null): ByteArray {
        require(method in setOf("GET", "PUT", "DELETE"))
        require(id == null || id.matches(Regex("[a-f0-9]{32}")))
        require(filePart==null || (id!=null && (filePart=="manifest" || filePart=="delete" || filePart.matches(Regex("[a-f0-9]{32}")))))
        require((method == "PUT") == (payload != null))
        require(method == "GET" || id != null || catalogue)
        require(payload == null || payload.size in 37..(Vault.MAX_FILE + 8192))
        val path=if(catalogue) "/catalogue" else if(filePart==null) "/objects"+(id?.let { "/$it" } ?: "") else "/files/$id"+(if(filePart=="delete") "" else "/$filePart")
        val conn = URL(endpoint + "/v1/devices/" + device + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.connectTimeout = 10000
            conn.readTimeout = 30000
            conn.setRequestProperty("Authorization", "Bearer $token")
            if(catalogue&&method=="PUT")conn.setRequestProperty(if(expectedCatalogue==null)"If-None-Match" else "If-Match",expectedCatalogue?:"*")
            if (payload != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/octet-stream")
                conn.setFixedLengthStreamingMode(payload.size)
                conn.outputStream.use { it.write(payload) }
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val denied=if(code==401 && conn.contentType?.substringBefore(';')?.trim()=="application/json") {
                    conn.errorStream?.use { input ->
                        val out=ByteArrayOutputStream();val b=ByteArray(128)
                        while(out.size()<=512){val n=input.read(b);if(n<0)break;out.write(b,0,n)}
                        out.size()<=512 && out.toString("UTF-8").trim()=="{\"error\":\"unauthorized\"}"
                    } ?: false
                }else false
                throw HttpFailure(code,denied)
            }
            if (code != 200 && !(method == "PUT" && code == 201)) throw InvalidResponse()
            val binary = method == "GET" && (id != null || catalogue)
            val expected = if (binary) "application/octet-stream" else "application/json"
            if (conn.contentType?.substringBefore(';')?.trim()?.lowercase(java.util.Locale.ROOT) != expected) throw InvalidResponse()
            val max = if (binary) Vault.MAX_FILE + 8192 else if (method == "GET") 400000 else 1024
            if (conn.contentLengthLong > max) throw InvalidResponse()
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            conn.inputStream.use { input ->
                while (true) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException()
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (n > max - out.size()) throw InvalidResponse()
                    out.write(buffer, 0, n)
                }
            }
            if (conn.contentLengthLong >= 0 && conn.contentLengthLong != out.size().toLong()) throw IOException("Incomplete response")
            return out.toByteArray()
        } finally { conn.disconnect() }
    }
    fun putPart(file:String,part:String,payload:ByteArray) {
        for(attempt in 0..2) {
            try {
                request("PUT",file,payload,part)
                val readBack=request("GET",file,filePart=part)
                try {if(!readBack.contentEquals(payload))throw InvalidResponse()}finally{readBack.fill(0)}
                return
            }
            catch(e:IOException) {if(e is javax.net.ssl.SSLException || attempt==2)throw e;Thread.sleep(500L*(attempt+1))}
        }
    }
    fun upload(id: String, payload: ByteArray) {
        for (attempt in 0..2) {
            try {
                request("PUT", id, payload)
                // Acknowledgement alone does not establish that the stored object matches.
                val stored = request("GET", id)
                try { if (!stored.contentEquals(payload)) throw InvalidResponse() }
                finally { stored.fill(0) }
                return
            } catch (e: IOException) {
                if (e is javax.net.ssl.SSLException || attempt == 2 || Thread.currentThread().isInterrupted) throw e
                Thread.sleep(500L * (attempt + 1))
            }
        }
    }
}
