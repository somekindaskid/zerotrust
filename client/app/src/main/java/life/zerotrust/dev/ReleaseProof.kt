package life.zerotrust.dev

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Canonical development envelope shared with server/release-manifest.ts. */
object ReleaseProof {
    data class Release(val version:String,val platform:String,val sha256:String,val size:Long,val commit:String)
    fun canonical(r:Release):ByteArray {
        require(r.version.length<=64 && r.version.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[a-z0-9.]+)?")))
        require(r.platform=="android" || r.platform=="windows")
        require(r.sha256.matches(Regex("[a-f0-9]{64}")) && r.size in 1..200L*1024*1024)
        require(r.commit.matches(Regex("[a-f0-9]{40}")))
        return ("{\"schema\":1,\"version\":\""+r.version+"\",\"platform\":\""+r.platform+
            "\",\"sha256\":\""+r.sha256+"\",\"size\":"+r.size+",\"commit\":\""+r.commit+"\"}").toByteArray(Charsets.UTF_8)
    }
    fun verify(r:Release,signature:String,publicPem:String,sha256:String,size:Long) {
        require(r.platform=="android" && r.sha256==sha256 && r.size==size)
        require(signature.matches(Regex("[A-Za-z0-9+/]{86}==")))
        val pem=publicPem.trim()
        require(pem.startsWith("-----BEGIN PUBLIC KEY-----") && pem.endsWith("-----END PUBLIC KEY-----"))
        val body=pem.removePrefix("-----BEGIN PUBLIC KEY-----").removeSuffix("-----END PUBLIC KEY-----").filterNot { it.isWhitespace() }
        require(body.length in 1..256)
        val key=KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(body)))
        val verifier=Signature.getInstance("Ed25519")
        verifier.initVerify(key); verifier.update(canonical(r))
        require(verifier.verify(Base64.getDecoder().decode(signature))) { "Release signature mismatch" }
    }
}
