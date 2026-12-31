package com.metrolist.shared.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The release that always holds the newest iPhone app. Its name carries the version, as in "Lanfy 14.2.22 para iPhone". */
const val IPHONE_RELEASE_URL = "https://api.github.com/repos/Lzdeveloperbr/Metrolist/releases/tags/iphone"

@Serializable
data class IphoneRelease(
    val name: String,
    @SerialName("html_url") val htmlUrl: String,
) {
    val version: String get() = name.split(' ').firstOrNull { it.firstOrNull()?.isDigit() == true }.orEmpty()
}

private val json = Json { ignoreUnknownKeys = true }

/** Returns the iPhone release when it is newer than [currentVersion]. */
fun newerIphoneRelease(
    responseJson: String,
    currentVersion: String,
): IphoneRelease? {
    val release = json.decodeFromString<IphoneRelease>(responseJson)
    val latest = ReleaseVersion.parse(release.version) ?: return null
    val current = ReleaseVersion.parse(currentVersion) ?: return null
    return release.takeIf { latest > current }
}
