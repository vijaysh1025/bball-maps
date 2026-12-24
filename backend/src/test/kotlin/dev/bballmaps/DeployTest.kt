package dev.bballmaps

import dev.bballmaps.api.ErrorHandler
import dev.bballmaps.api.RateLimiter
import dev.bballmaps.api.clientAddress
import dev.bballmaps.auth.UserError
import java.time.Duration
import java.util.concurrent.CompletionException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeployTest {
    @Test
    fun `reads the postgres url hosts hand out`() {
        assertEquals(
            DbSettings("jdbc:postgresql://db.example.com:5433/app?sslmode=require", "me", "p@ss:w+rd"),
            dbSettings("postgres://me:p%40ss:w+rd@db.example.com:5433/app?sslmode=require", null, null),
        )
        assertEquals("jdbc:postgresql://db/app", dbSettings("postgresql://me:x@db/app", null, null).jdbcUrl)
    }

    @Test
    fun `keeps jdbc urls and separate credentials`() {
        val url = "jdbc:postgresql://localhost:5432/bballmaps"
        assertEquals(DbSettings(url, "bballmaps", "bballmaps"), dbSettings(url, null, null))
        assertEquals(DbSettings(url, "a", "b"), dbSettings(url, "a", "b"))
        assertEquals("b", dbSettings("postgres://me:x@db/app", null, "b").password)
    }

    @Test
    fun `production needs a database, email and no dev codes`() {
        val smtp = SmtpSettings("smtp.example.com", 587, "u", "p", "app@example.com", tls = true)
        assertEquals(emptyList(), Config.productionProblems(databaseUrlSet = true, devLoginCodes = false, smtp = smtp))
        assertEquals(3, Config.productionProblems(databaseUrlSet = false, devLoginCodes = true, smtp = null).size)
        assertEquals(1, Config.productionProblems(databaseUrlSet = true, devLoginCodes = false, smtp = smtp.copy(from = "")).size)
    }

    @Test
    fun `does not trust addresses the caller made up`() {
        assertEquals("10.0.0.1", clientAddress("10.0.0.1", listOf("6.6.6.6"), trustedProxies = 0))
        assertEquals("1.2.3.4", clientAddress("10.0.0.1", listOf("6.6.6.6, 1.2.3.4"), trustedProxies = 1))
        assertEquals("1.2.3.4", clientAddress("10.0.0.1", listOf("6.6.6.6", "1.2.3.4, 10.0.0.9"), trustedProxies = 2))
        assertEquals("10.0.0.1", clientAddress("10.0.0.1", emptyList(), trustedProxies = 1))
    }

    @Test
    fun `limits each key on its own`() {
        val limiter = RateLimiter(2, Duration.ofHours(1))
        repeat(2) { limiter.check("a") }
        assertFailsWith<UserError> { limiter.check("a") }
        limiter.check("b")
    }

    @Test
    fun `shows user errors and hides the rest`() {
        assertEquals("Sign in first", ErrorHandler.visible(CompletionException(UserError("Sign in first"))).message)
        val hidden = ErrorHandler.visible(IllegalStateException("password authentication failed for db.internal"))
        assertTrue(hidden is UserError)
        assertFalse("db.internal" in hidden.message!!)
    }
}
