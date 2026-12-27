package app.jannetra.updates

import org.junit.Assert.*
import org.junit.Test
import java.net.URI

class UpdatePolicyTest {
    private val good = Asset("JanNetra-Cloud-Test-0.10.0.apk", 50, "sha256:" + "a".repeat(64))
    private val release = Release("v0.10.0", false, false, listOf(good))

    @Test fun versions() {
        assertTrue(UpdatePolicy.newer(release.tag_name, "0.9.8"))
        listOf("v0.4.0", "v0.3.9", "v1.0", "v1.0.0-alpha", "v1.0.0/other", "v99999999999.2.3").forEach {
            assertFalse(UpdatePolicy.newer(it, "0.4.0"))
        }
    }

    @Test fun redirects() {
        assertTrue(UpdatePolicy.trusted(URI("https://release-assets.githubusercontent.com/example")))
        listOf("http://github.com", "https://github.com.bad.invalid", "https://github.com@evil.invalid",
            "https://evil@github.com", "https://github.com:8080").forEach { assertFalse(UpdatePolicy.trusted(URI(it))) }
    }

    @Test fun identity() {
        fun verify(id: String = "app.jannetra", code: Long = 4, keys: Set<String> = setOf("key"),
                   version: String = "0.5.0") =
            UpdatePolicy.verifyIdentity("app.jannetra", 3, setOf("key"), id, code, keys, version, "v0.5.0")
        verify()
        assertThrows(IllegalArgumentException::class.java) { verify(id = "another.app") }
        assertThrows(IllegalArgumentException::class.java) { verify(code = 3) }
        assertThrows(IllegalArgumentException::class.java) { verify(code = 2) }
        assertThrows(IllegalArgumentException::class.java) { verify(keys = setOf("another-key")) }
        assertThrows(IllegalArgumentException::class.java) { verify(keys = emptySet()) }
        assertThrows(IllegalArgumentException::class.java) { verify(version = "0.4.1") }
    }

    @Test fun assets() {
        assertEquals(good, UpdatePolicy.asset(release, true))
        assertThrows(Exception::class.java) { UpdatePolicy.asset(release, false) }
        listOf(release.copy(draft = true), release.copy(prerelease = true),
            release.copy(assets = listOf(good, good)), release.copy(assets = listOf(good.copy(size = 0))),
            release.copy(assets = listOf(good.copy(size = 104857601))),
            release.copy(assets = listOf(good.copy(digest = null))),
            release.copy(assets = listOf(good.copy(digest = "sha256:ff")))).forEach {
            assertThrows(Exception::class.java) { UpdatePolicy.asset(it, true) }
        }
    }
}
