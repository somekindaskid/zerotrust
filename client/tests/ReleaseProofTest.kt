package life.zerotrust.dev

import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.fail

class ReleaseProofTest {
    private fun rejects(action:()->Unit) {
        try { action(); fail("Expected rejection") } catch(_:Exception) {}
    }
    @Test fun verifiesAndRejectsTampering() {
        val keys=KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val pem="-----BEGIN PUBLIC KEY-----\n"+Base64.getEncoder().encodeToString(keys.public.encoded)+"\n-----END PUBLIC KEY-----"
        val r=ReleaseProof.Release("0.1.0-dev","android","a".repeat(64),123,"b".repeat(40))
        val expected="{\"schema\":1,\"version\":\"0.1.0-dev\",\"platform\":\"android\",\"sha256\":\""+ "a".repeat(64)+"\",\"size\":123,\"commit\":\""+"b".repeat(40)+"\"}"
        assertEquals(expected,ReleaseProof.canonical(r).toString(Charsets.UTF_8))
        val signer=Signature.getInstance("Ed25519")
        signer.initSign(keys.private); signer.update(expected.toByteArray(Charsets.UTF_8))
        val sig=Base64.getEncoder().encodeToString(signer.sign())
        ReleaseProof.verify(r,sig,pem,r.sha256,123)
        rejects { ReleaseProof.verify(r,sig,pem,"c".repeat(64),123) }
        rejects { ReleaseProof.verify(r,sig,pem,r.sha256,124) }
        rejects { ReleaseProof.verify(r.copy(version="0.2.0"),sig,pem,r.sha256,123) }
        rejects { ReleaseProof.verify(r.copy(platform="windows"),sig,pem,r.sha256,123) }
        val other=KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val wrong="-----BEGIN PUBLIC KEY-----\n"+Base64.getEncoder().encodeToString(other.public.encoded)+"\n-----END PUBLIC KEY-----"
        rejects { ReleaseProof.verify(r,sig,wrong,r.sha256,123) }
    }
}
