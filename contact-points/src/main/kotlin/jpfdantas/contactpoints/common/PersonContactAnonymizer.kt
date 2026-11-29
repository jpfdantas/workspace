package jpfdantas.contactpoints.common

/**
 * Polymorphic contract implemented by contact-point domain modules to propagate LGPD Art. 18 anonymization.
 */
interface PersonContactAnonymizer {
    fun anonymizeByPersonId(input: AnonymizeContactsInput): Int
}
