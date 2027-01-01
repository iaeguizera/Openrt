package app.openrt.nativeapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsAppLinkTest {
    private fun draft(contact: String, text: String, vararg requests: String) =
        whatsAppDrafts(listOf(whatsAppLog(contact, text)), requests.toList()) { null }.single()

    @Test fun montaLinkComNumeroDoPedido() {
        assertEquals("https://wa.me/5511999999999?text=Oi%2C%20tudo%3F",
            draft("", "Oi, tudo?", "Para (11) 99999-9999.").url)
    }

    @Test fun naoConfundeConteudoComDestinatario() {
        assertNull(draft("Ana", "Pix: 11988887777", "manda o pix 11988887777 pra Ana").phone)
        assertNull(phoneIn("CPF 123.456.789-09"))
        assertNull(draft("João", "Oi", "manda pro João", "(11) 99999-9999").phone)
    }

    @Test fun nomesEquivalentesEVariosDestinatarios() {
        assertEquals(aliasKey("Mãe"), aliasKey("minha mae"))
        val logs = listOf(whatsAppLog("Ana", "Oi"), whatsAppLog("Bia", "Oi"), whatsAppLog("ana", "Olá"))
        assertEquals(listOf("Olá", "Oi"), whatsAppDrafts(logs, emptyList()) { null }.map { it.text })
    }

    @Test fun ferramentaExigeMensagem() {
        assertEquals("MISSING_ARG:message", AssistantPolicy.checkCall("whatsapp_message", mapOf("message" to " ")))
    }
}
