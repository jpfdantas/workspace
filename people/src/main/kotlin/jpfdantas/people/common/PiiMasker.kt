package jpfdantas.people.common

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * LGPD privacy utilities for irreversible pseudonymization and log-safe PII masking.
 */
object PiiMasker {
    private const val CPF_VISIBLE_TAIL = 2
    private const val EMAIL_PREFIX_CHARS = 1
    private const val PHONE_VISIBLE_TAIL = 4
    private const val HEX_MASK = 0xff
    private const val HEX_RADIX = 16

    fun maskCpf(cpf: String): String {
        val digits = cpf.filter { it.isDigit() }
        if (digits.length <= CPF_VISIBLE_TAIL) {
            return "***.***.***-**"
        }
        return "***.***.***-${digits.takeLast(CPF_VISIBLE_TAIL)}"
    }

    fun maskEmail(email: String): String {
        val atIndex = email.indexOf('@')
        if (atIndex <= EMAIL_PREFIX_CHARS) {
            return "***"
        }
        return "${email.take(EMAIL_PREFIX_CHARS)}***${email.substring(atIndex)}"
    }

    fun maskPhone(phone: String): String {
        if (phone.length <= PHONE_VISIBLE_TAIL) {
            return "****"
        }
        return "****${phone.takeLast(PHONE_VISIBLE_TAIL)}"
    }

    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { byte ->
            (byte.toInt() and HEX_MASK).toString(HEX_RADIX).padStart(2, '0')
        }
    }
}
