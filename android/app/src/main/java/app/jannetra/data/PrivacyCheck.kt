package app.jannetra.data

/** A local hint only. Never transmit drafts to a classifier. */
object PrivacyCheck {
    private val contact = Regex("""[\w.+-]+@[\w.-]+\.\w{2,}|(?:\p{Nd}[ .()-]?){9,}\p{Nd}""")
    fun containsContact(text: String) = contact.containsMatchIn(text)
}
