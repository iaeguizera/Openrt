package app.openrt.nativeapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class MinimalAndRemindersTest {

    @Test
    fun formatMinimalError_stripsRawJsonAndClassifiesHttpStatus() {
        val raw = """Limite temporário atingido em Groq (openai/gpt-oss-120b).
Groq: HTTP 429 — {"error":{"message":"Rate limit reached for key gsk_supersecret1234567890","code":429}}"""
        val err = formatMinimalError(raw, HttpStatusException(429, raw))
        assertEquals("Limite atingido", err.title)
        assertEquals(ErrorSeverity.WARNING, err.severity)
        assertTrue(err.canRetry)
        assertFalse(err.compactText.contains("{"))
        assertFalse(err.compactText.contains("gsk_supersecret1234567890"))
        assertFalse(err.technicalDetail.contains("gsk_supersecret1234567890"))
    }

    @Test
    fun formatMinimalError_mapsNetworkTimeoutAuthAndCancelCleanly() {
        assertEquals("Sem conexão", formatMinimalError("", UnknownHostException("api.groq.com")).title)
        assertEquals("Tempo esgotado", formatMinimalError("", SocketTimeoutException("read timed out")).title)
        assertEquals("Chave inválida", formatMinimalError("HTTP 401", HttpStatusException(401, "unauthorized")).title)
        assertEquals("Sem créditos", formatMinimalError("HTTP 402", HttpStatusException(402, "no credit")).title)
        assertEquals("Conversa muito longa", formatMinimalError("HTTP 413", HttpStatusException(413, "too big")).title)
        assertEquals("Modelo indisponível", formatMinimalError("HTTP 404", HttpStatusException(404, "missing")).title)

        val cancel = formatMinimalError("Geração interrompida. Texto salvo.")
        assertEquals(ErrorSeverity.INFO, cancel.severity)
        assertFalse(cancel.canRetry)

        assertEquals(
            "Conteúdo sensível bloqueado",
            formatMinimalError(AssistantPolicy.blockMessage("SECRET", "pt-BR")).title
        )
        assertEquals(
            "Conteúdo sensível bloqueado",
            formatMinimalError(AssistantPolicy.blockMessage("SECRET", "en")).title
        )
        assertEquals(
            "Chave inválida",
            formatMinimalError("HTTP 401 — client secret invalid", HttpStatusException(401, "client secret invalid")).title
        )
    }

    @Test
    fun extractProviderErrorHint_readsNestedMessageSafely() {
        val body = """prefix {"error":{"message":"Quota   exceeded\nfor model"}}"""
        assertEquals("Quota exceeded for model", extractProviderErrorHint(body))
        assertNull(extractProviderErrorHint("plain text without json"))
    }

    @Test
    fun parseReminderCommand_supportsRelativeCombinedAndClockFormats() {
        val now = 1_700_000_000_000L
        val rel = parseReminderCommand("15m Beber água", nowMs = now)
        assertNotNull(rel)
        assertEquals("Beber água", rel!!.text)
        assertEquals(now + 15 * 60_000L, rel.triggerAtMs)

        val combo = parseReminderCommand("1h30m Revisar PR", nowMs = now)
        assertNotNull(combo)
        assertEquals(now + 90 * 60_000L, combo!!.triggerAtMs)

        val clock = parseReminderCommand("18:30 Ligar para casa", nowMs = now)
        assertNotNull(clock)
        assertTrue(clock!!.triggerAtMs > now)
        assertEquals("Ligar para casa", clock.text)

        assertNull(parseReminderCommand("invalid texto", nowMs = now))
        assertNull(parseReminderCommand("15m", nowMs = now))
        assertNull(parseReminderCommand("25:00 errado", nowMs = now))
        assertNull(parseReminderCommand("1s curto", nowMs = now))
    }

    @Test
    fun reminderSerialization_roundTripsAndSortsPendingFirst() {
        val items = listOf(
            LocalReminder(1L, "Feito", 2_000L, done = true),
            LocalReminder(2L, "Mais tarde", 5_000L, done = false),
            LocalReminder(3L, "Logo", 3_000L, done = false)
        )
        val restored = deserializeReminders(serializeReminders(items))
        assertEquals(listOf(3L, 2L, 1L), restored.map { it.id })
        assertEquals("em 2h 30m", formatRelativeTime(nowMs = 0L, triggerAtMs = (2 * 3600 + 30 * 60) * 1000L))
        assertEquals("vencido", formatRelativeTime(nowMs = 5_000L, triggerAtMs = 4_000L))
    }

    @Test
    fun circuitBreaker_resetAllClearsOpenProviders() {
        val cb = ProviderCircuitBreaker(limiteFalhas = 1, cooldownMs = 60_000L)
        assertTrue(cb.registrarFalha("Groq"))
        assertTrue(cb.estaAberto("Groq"))
        cb.resetAll()
        assertFalse(cb.estaAberto("Groq"))
    }
}
