package life.zerotrust.dev

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

/** Synthetic local-only checks; never use owner credentials. */
fun main(args: Array<String>) {
    check(ServerEndpoint.normalize("https://BACKUP.example.com:443/") == "https://backup.example.com")
    for (bad in listOf("http://192.168.1.5:8787", "https://user@backup.example.com", "https://backup.example.com/path", "https://backup.example.com?key=x", "https://backup.example.com:99999")) {
        check(runCatching { ServerEndpoint.normalize(bad) }.isFailure)
    }
    val device = "0123456789abcdef0123456789abcdef"
    val token = Vault.newKey()
    val id = Vault.newId()
    val key = Vault.key(Vault.newKey())
    val original = "synthetic backup contents".toByteArray()
    val payload = Vault.seal(key,id,"sample.txt",original)
    if (args.isNotEmpty()) {
        val transport = BackupTransport(ServerEndpoint.LOCAL,requireNotNull(System.getenv("ZT_TEST_DEVICE")),requireNotNull(System.getenv("ZT_TEST_TOKEN")))
        transport.upload(id,payload)
        val restored = Vault.open(key,id,transport.request("GET",id))
        check(restored.name == "sample.txt" && restored.data.contentEquals(original))
        println("VERIFIED")
        check(readln() == "revoked")
        val failure = runCatching { transport.request("GET",id) }.exceptionOrNull()
        check(failure is BackupTransport.HttpFailure && failure.code == 401)
        println("PASS: real Node API encrypted upload, read-back, authenticated restore and revocation")
        key.fill(0); restored.data.fill(0)
        return
    }
    val transport = BackupTransport(ServerEndpoint.LOCAL,device,token)
    var mode = "valid"
    val puts = AtomicInteger()
    val gets = AtomicInteger()
    val server = HttpServer.create(InetSocketAddress("127.0.0.1",8787),0)
    server.createContext("/") { exchange ->
        try {
            check(exchange.requestHeaders.getFirst("Authorization") == "Bearer $token")
            val put = exchange.requestMethod == "PUT"
            if (put) {
                puts.incrementAndGet()
                check(exchange.requestBody.readBytes().contentEquals(payload))
            } else gets.incrementAndGet()
            var code = if (put) 201 else 200
            var type = if (put) "application/json" else "application/octet-stream"
            var body = if (put) "{\"ok\":true}".toByteArray() else payload
            when (mode) {
                "redirect" -> { code = 302; exchange.responseHeaders.set("Location","http://127.0.0.1:8787/leaked") }
                "unauthorized" -> code = 401
                "revoked" -> {code=401;type="application/json";body="{\"error\":\"unauthorized\"}".toByteArray()}
                "proxy" -> {code=403;type="text/html";body="Blocked".toByteArray()}
                "html" -> type = "text/html"
                "empty" -> code = 204
                "corrupt" -> if (!put) body = payload.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
                "oversized" -> if (!put) body = ByteArray(Vault.MAX_FILE+8193)
                "disconnect" -> if (put && puts.get() == 1) { exchange.close(); return@createContext }
            }
            exchange.responseHeaders.set("Content-Type",type)
            exchange.sendResponseHeaders(code,if (code == 204) -1 else body.size.toLong())
            if (code != 204) exchange.responseBody.write(body)
        } finally { exchange.close() }
    }
    server.start()
    try {
        transport.upload(id,payload)
        check(puts.get() == 1 && gets.get() == 1)
        for (bad in listOf("redirect","unauthorized","html","empty","corrupt","oversized")) {
            mode = bad; puts.set(0); gets.set(0)
            check(runCatching { transport.upload(id,payload) }.isFailure) { "Accepted $bad" }
            check(puts.get() == 1) { "Retried rejected or corrupt response" }
            if (bad == "redirect") check(gets.get() == 0) { "Followed redirect" }
        }
        mode = "disconnect"; puts.set(0); gets.set(0)
        transport.upload(id,payload)
        check(puts.get() == 2 && gets.get() == 1)
        check(runCatching { transport.request("GET","../escape") }.isFailure)
        mode="revoked"
        val rejected=runCatching{transport.request("GET")}.exceptionOrNull()
        check(rejected is BackupTransport.HttpFailure && rejected.rejectedPairing)
        mode="proxy"
        val proxy=runCatching{transport.request("GET")}.exceptionOrNull()
        check(proxy is BackupTransport.HttpFailure && !proxy.rejectedPairing)
        println("PASS: verified upload, bounded responses, redirect refusal, authentication failure, corruption and identical retry")
    } finally { server.stop(0); key.fill(0) }
}
