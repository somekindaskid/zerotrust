package life.zerotrust.dev

import org.junit.Test
import org.junit.Assert.*

class EndpointTest {
    @Test fun acceptsOnlyCanonicalHttpsOrExplicitDebugLoopback() {
        assertEquals("https://example.test",Endpoint.normalize("HTTPS://EXAMPLE.TEST:443/"))
        assertEquals("https://example.test:8443",Endpoint.normalize("https://example.test:8443"))
        assertEquals(Endpoint.LOCAL,Endpoint.normalize(Endpoint.LOCAL,true))
        for(value in listOf(Endpoint.LOCAL,"http://example.test","https://user@example.test",
            "https://example.test/path","https://example.test?key=x","https://example.test#x",
            "https://example.test:99999","file:///tmp/test")) {
            assertTrue(runCatching { Endpoint.normalize(value) }.isFailure)
        }
    }
}
