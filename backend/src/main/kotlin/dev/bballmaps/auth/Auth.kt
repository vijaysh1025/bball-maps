package dev.bballmaps.auth

import dev.bballmaps.Config
import dev.bballmaps.db.Db
import dev.bballmaps.db.exec
import dev.bballmaps.db.query
import jakarta.mail.MessagingException
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.OffsetDateTime
import java.util.Base64

/** A problem the caller can fix; its message is shown in the app as is. */
class UserError(message: String) : RuntimeException(message)

/** The signed-in user behind a request. */
data class Principal(val userId: Long, val email: String) {
    val isAdmin: Boolean get() = email in Config.adminEmails
}

/**
 * Email sign-in with one-time codes, and bearer-token sessions. Codes and tokens are only
 * stored as SHA-256 hashes.
 */
object Auth {
    private val log = LoggerFactory.getLogger(Auth::class.java)
    private val random = SecureRandom()
    private val mailer = Config.smtp?.let(::Mailer)
    private val codeTtl = Duration.ofMinutes(15)
    private val sessionTtl = Duration.ofDays(90)
    private const val MAX_ATTEMPTS = 5
    private val emailRe = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""")

    fun normalizeEmail(email: String): String {
        val e = email.trim().lowercase()
        if (!emailRe.matches(e)) throw UserError("Enter a valid email address")
        return e
    }

    /** Creates a 6-digit code for [email], emails it and returns it (the caller decides whether to reveal it). */
    fun requestCode(email: String): String {
        val e = normalizeEmail(email)
        val recent = Db.use { c ->
            c.query(
                "select count(*) from login_codes where email = ? and created_at > now() - interval '10 minutes'",
                listOf(e),
            ) { it.getInt(1) }.first()
        }
        if (recent >= 5) throw UserError("Too many codes requested. Try again in a few minutes.")
        val code = (random.nextInt(900_000) + 100_000).toString()
        Db.use { c ->
            c.exec(
                "insert into login_codes (email, code_hash, expires_at) values (?, ?, ?)",
                listOf(e, sha256(code), OffsetDateTime.now().plus(codeTtl)),
            )
        }
        val mailer = mailer
        if (mailer == null) {
            log.info("sign-in code for $e: $code") // local development: no email is set up
        } else {
            try {
                mailer.sendCode(e, code)
            } catch (ex: MessagingException) {
                log.error("could not email a sign-in code", ex)
                throw UserError("We couldn't send the email. Check the address and try again.")
            }
        }
        return code
    }

    /** Checks the newest unused code for [email]; on success returns a new session token. */
    fun verifyCode(email: String, code: String): Pair<String, Principal> {
        val e = normalizeEmail(email)
        return Db.tx { c ->
            val row = c.query(
                """
                select id, code_hash, attempts from login_codes
                where email = ? and used_at is null and expires_at > now()
                order by created_at desc limit 1 for update
                """.trimIndent(),
                listOf(e),
            ) { Triple(it.getLong(1), it.getString(2), it.getInt(3)) }.firstOrNull()
                ?: throw UserError("That code has expired. Request a new one.")
            val (id, hash, attempts) = row
            if (attempts >= MAX_ATTEMPTS) throw UserError("Too many tries. Request a new code.")
            if (!MessageDigest.isEqual(hash.toByteArray(), sha256(code.trim()).toByteArray())) {
                c.exec("update login_codes set attempts = attempts + 1 where id = ?", listOf(id))
                c.commit()
                throw UserError("That code is not right.")
            }
            c.exec("update login_codes set used_at = now() where id = ?", listOf(id))
            val userId = c.query(
                "insert into users (email) values (?) on conflict (email) do update set email = excluded.email returning id",
                listOf(e),
            ) { it.getLong(1) }.first()
            val token = newToken()
            c.exec(
                "insert into sessions (token_hash, user_id, expires_at) values (?, ?, ?)",
                listOf(sha256(token), userId, OffsetDateTime.now().plus(sessionTtl)),
            )
            token to Principal(userId, e)
        }
    }

    /** The user for a bearer token, or null if it is unknown or expired. */
    fun principal(token: String): Principal? = Db.use { c ->
        c.query(
            """
            select u.id, u.email from sessions s join users u on u.id = s.user_id
            where s.token_hash = ? and s.expires_at > now()
            """.trimIndent(),
            listOf(sha256(token)),
        ) { Principal(it.getLong(1), it.getString(2)) }.firstOrNull()
    }

    fun signOut(token: String) = Db.use { c -> c.exec("delete from sessions where token_hash = ?", listOf(sha256(token))) }

    private fun newToken(): String {
        val bytes = ByteArray(32).also(random::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
