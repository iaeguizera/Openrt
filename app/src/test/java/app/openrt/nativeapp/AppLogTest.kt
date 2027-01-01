package app.openrt.nativeapp

import org.junit.Assert.assertFalse
import org.junit.Test

class AppLogTest {
    @Test fun mascaraChaves() {
        val out = redactSecrets("Bearer abc123segredo ?key=xyz987 gsk_abcdefgh12345")
        listOf("abc123segredo", "xyz987", "gsk_abcdefgh12345").forEach { assertFalse(out.contains(it)) }
    }
}
