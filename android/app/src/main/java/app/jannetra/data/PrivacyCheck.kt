package app.jannetra.data

/** A local hint only. Never transmit drafts to a classifier. */
object PrivacyCheck {
    private val contact = Regex(
        """[\p{L}\p{Nd}_.+-]+@[\p{L}\p{Nd}.-]+\.\p{L}{2,}|\+?\(?(?:\p{Nd}[ .()\-\u00a0]{0,3}){9,}\p{Nd}"""
    )

    fun containsContact(text: String) = contact.containsMatchIn(text)
    fun maskContact(text: String) = contact.replace(text, "[•••]")
}
