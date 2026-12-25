package app.jannetra.data

import java.security.SecureRandom
import kotlin.random.asKotlinRandom

object Alias {
    private val adjectives = listOf("Quiet", "Steady", "Bright", "Calm", "Sharp", "Patient", "Honest", "Careful")
    private val nouns = listOf("Witness", "Lantern", "Heron", "Banyan", "Compass", "Monsoon", "Sparrow", "Ledger")
    private val rnd = SecureRandom().asKotlinRandom()

    fun create(): String = "${adjectives.random(rnd)} ${nouns.random(rnd)} ${rnd.nextInt(100, 1000)}"
}
