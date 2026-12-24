package dev.bballmaps.auth

import dev.bballmaps.SmtpSettings
import jakarta.mail.Authenticator
import jakarta.mail.Message
import jakarta.mail.PasswordAuthentication
import jakarta.mail.Session
import jakarta.mail.Transport
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import java.util.Properties

/** Sends sign-in codes over SMTP, which every email provider offers. */
class Mailer(private val smtp: SmtpSettings) {
    private val session: Session = Session.getInstance(
        Properties().apply {
            put("mail.smtp.host", smtp.host)
            put("mail.smtp.port", smtp.port.toString())
            put("mail.smtp.auth", (smtp.user != null).toString())
            put("mail.smtp.connectiontimeout", TIMEOUT_MS)
            put("mail.smtp.timeout", TIMEOUT_MS)
            put("mail.smtp.writetimeout", TIMEOUT_MS)
            if (smtp.tls) {
                // 465 (and providers' alternative 2465) speak TLS from the start; other ports upgrade with STARTTLS
                if (smtp.port == 465 || smtp.port == 2465) {
                    put("mail.smtp.ssl.enable", "true")
                } else {
                    put("mail.smtp.starttls.enable", "true")
                    put("mail.smtp.starttls.required", "true")
                }
                put("mail.smtp.ssl.checkserveridentity", "true")
            }
        },
        smtp.user?.let { user ->
            object : Authenticator() {
                override fun getPasswordAuthentication() = PasswordAuthentication(user, smtp.password.orEmpty())
            }
        },
    )

    fun sendCode(to: String, code: String) {
        val message = MimeMessage(session).apply {
            setFrom(InternetAddress(smtp.from))
            setRecipient(Message.RecipientType.TO, InternetAddress(to, true))
            setSubject("Your Bball Maps sign-in code: $code", "UTF-8")
            setText("Your sign-in code is $code. It works for 15 minutes.\n\nIf you didn't ask for it, ignore this email.\n", "UTF-8")
        }
        Transport.send(message)
    }

    private companion object {
        const val TIMEOUT_MS = "10000"
    }
}
