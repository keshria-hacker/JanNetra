package app.jannetra.updates

import kotlinx.serialization.Serializable
import java.net.URI

@Serializable
internal data class Asset(val name: String, val size: Long, val digest: String? = null)

@Serializable
internal data class Release(val tag_name: String, val draft: Boolean, val prerelease: Boolean, val assets: List<Asset>)

internal object UpdatePolicy {
    const val repo = "keshria-hacker/JanNetra"
    private val tag = Regex("v(0|[1-9][0-9]{0,8})[.](0|[1-9][0-9]{0,8})[.](0|[1-9][0-9]{0,8})")
    private val hosts = setOf("github.com", "api.github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")

    fun newer(candidate: String, current: String): Boolean {
        val next = tag.matchEntire(candidate)?.groupValues ?: return false
        val installed = tag.matchEntire("v$current")?.groupValues ?: return false
        for (i in 1..3) {
            val diff = next[i].toInt() - installed[i].toInt()
            if (diff != 0) return diff > 0
        }
        return false
    }

    fun trusted(uri: URI) = uri.scheme == "https" && uri.host in hosts &&
        uri.userInfo == null && uri.port in listOf(-1, 443)

    fun <T> verifyIdentity(
        installedId: String, installedCode: Long, installedSigners: Set<T>,
        apkId: String, apkCode: Long, apkSigners: Set<T>, apkVersion: String?, expectedTag: String,
    ) {
        require(apkId == installedId && "v$apkVersion" == expectedTag)
        require(apkCode > installedCode)
        require(installedSigners.isNotEmpty() && installedSigners == apkSigners)
    }

    fun asset(release: Release, cloud: Boolean): Asset {
        require(!release.draft && !release.prerelease && tag.matches(release.tag_name))
        val base = if (cloud) "JanNetra-Cloud-Test" else "JanNetra"
        val file = release.assets.single {
            it.name == "$base.apk" || it.name == "$base-${release.tag_name.drop(1)}.apk"
        }
        require(file.size in 1..104857600L && file.digest?.matches(Regex("sha256:[a-f0-9]{64}")) == true)
        return file
    }
}
