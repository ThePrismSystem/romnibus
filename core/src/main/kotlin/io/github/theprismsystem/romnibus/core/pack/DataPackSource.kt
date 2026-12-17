package io.github.theprismsystem.romnibus.core.pack

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException

/** A published data pack: its release tag, its manifest, and the download URL of each asset by name. */
data class PackRelease(
    val tag: String,
    val manifest: DataPackManifest,
    val assetUrls: Map<String, String>,
)

/** GitHub refused the request for this network until [resetEpochSeconds], when it said. */
class RateLimitedException(
    val resetEpochSeconds: Long?,
) : DataPackException("GitHub's request limit for this network is used up")

/** Finds the newest data pack among the repository's GitHub releases. */
class DataPackSource(
    private val http: Http,
    private val api: String = "https://api.github.com",
    private val repo: String = "ThePrismSystem/romnibus",
) {
    @Serializable
    private data class Release(
        @SerialName("tag_name") val tag: String,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    private data class Asset(
        val name: String,
        @SerialName("browser_download_url") val url: String,
    )

    /**
     * The newest published release with a `data-` tag and a manifest, or null when there's none. Data releases are
     * weekly and app releases rarer, so the newest 30 releases always hold one when any exists.
     */
    fun latest(): PackRelease? {
        val text = fetch("$api/repos/$repo/releases?per_page=$PER_PAGE", API_HEADERS)
        val releases = readable { json.decodeFromString(ListSerializer(Release.serializer()), text) }
        val release =
            releases.firstOrNull { release ->
                !release.draft &&
                    !release.prerelease &&
                    release.tag.startsWith(TAG_PREFIX) &&
                    release.assets.any { it.name == MANIFEST }
            } ?: return null
        val urls = release.assets.associate { it.name to it.url }
        return PackRelease(release.tag, DataPacks.parse(fetch(urls.getValue(MANIFEST))), urls)
    }

    private fun fetch(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): String =
        try {
            http.get(url, headers).use { response ->
                response.requireOk(url)
                response.body.readBytes().decodeToString()
            }
        } catch (e: IOException) {
            throw e as? DataPackException ?: DataPackException("Data packs can't be fetched: ${e.message}", e)
        }

    private fun <T> readable(read: () -> T): T =
        try {
            read()
        } catch (e: IllegalArgumentException) {
            throw DataPackException("GitHub's list of releases can't be read", e)
        }

    private companion object {
        const val PER_PAGE = 30
        const val TAG_PREFIX = "data-"
        const val MANIFEST = "manifest.json"
        val API_HEADERS = mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28")
        val json = Json { ignoreUnknownKeys = true }
    }
}

private const val FORBIDDEN = 403
private const val TOO_MANY_REQUESTS = 429
private val SUCCESS = 200..299

/** Throws [RateLimitedException] for GitHub's rate limit answers and [DataPackException] for any other failure. */
internal fun HttpResponse.requireOk(url: String) {
    val limited = status == TOO_MANY_REQUESTS || (status == FORBIDDEN && header("x-ratelimit-remaining") == "0")
    if (limited) throw RateLimitedException(header("x-ratelimit-reset")?.toLongOrNull())
    if (status !in SUCCESS) throw DataPackException("The server answered $status for $url")
}
