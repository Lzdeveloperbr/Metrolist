package com.metrolist.shared.playlistimport

import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import com.metrolist.shared.api.YouTubeRepository
import com.metrolist.shared.api.YouTubeRepository.PlaybackTrackingSession
import com.metrolist.shared.api.playlistSongOccurrences
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.ArtistEntity
import com.metrolist.shared.db.entities.ImportTrackMatch
import com.metrolist.shared.db.entities.PlaylistEntity
import com.metrolist.shared.db.entities.PlaylistSongMap
import com.metrolist.shared.db.entities.SongArtistMap
import com.metrolist.shared.db.entities.SongEntity
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.favorites
import com.metrolist.shared.generated.resources.import_source_youtube_music
import com.metrolist.shared.generated.resources.imported_playlist
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.artworkExplicitness
import com.metrolist.shared.model.toEntity
import com.metrolist.shared.playlist.PlaylistChanges
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

internal suspend fun resolveSongByVideoIdOrFallback(
    videoId: String?,
    metadataLookup: suspend (String) -> SongItem?,
    fallback: suspend () -> SongItem?,
): SongItem? {
    if (videoId != null) metadataLookup(videoId)?.let { return it }
    return fallback()
}

class PlaylistImportManager(
    private val database: MusicDatabase,
    private val repository: YouTubeRepository,
) {
    /**
     * [onProgress] is told to be waiting while YouTube Music does not answer. If that lasts too long, the matches found
     * until then come with an [InterruptedResolutionException].
     */
    suspend fun resolveImportTracks(
        tracks: List<CsvTrack>,
        destination: Destination?,
        provider: ImportSourceType?,
        onProgress: (resolved: Int, total: Int, currentTrack: CsvTrack?, waiting: Boolean) -> Unit = { _, _, _, _ -> },
    ): List<Pair<CsvTrack, SongItem>> {
        if (tracks.size > MAX_PLAYLIST_TRACKS) throw ImportException(ImportErrorKey.TooManyTracks)
        val results = arrayOfNulls<Pair<CsvTrack, SongItem>>(tracks.size)
        try {
            fillImportMatches(results, tracks, destination, provider, onProgress)
        } catch (error: ImportException) {
            val matches = results.filterNotNull()
            throw if (matches.isEmpty()) error else InterruptedResolutionException(matches, error)
        }
        return results.filterNotNull()
    }

    /** Songs that earlier imports from [provider] found for [tracks], so that they need no search. Those of [playlist] go first. */
    private suspend fun earlierMatches(
        tracks: List<CsvTrack>,
        provider: ImportSourceType,
        playlist: PlaylistEntity?,
    ): Map<String, SongItem> {
        val trackKeys = tracks.mapTo(mutableSetOf()) { it.matchKey() }
        val matches =
            database
                .importTrackMatchDao()
                .importTrackMatches(provider.name)
                .filter { it.trackKey.removePrefix(CHOSEN_BY_HAND) in trackKeys }
                .sortedBy { it.playlistId == playlist?.id }
        val songs = database.dao().getSongsByIds(matches.map(ImportTrackMatch::songId)).associateBy { it.id }
        return matches.mapNotNull { match -> songs[match.songId]?.let { match.trackKey to it.toSongItem() } }.toMap()
    }

    /** Importing liked songs again must not search for the ones that are liked already. */
    private suspend fun likedSongsByTitle(): Map<String, List<SongItem>> =
        database
            .dao()
            .likedSongsByRowIdAsc()
            .first()
            .map { it.toSongItem() }
            .groupBy { titleStart(it.title) }

    // Matching titles only differ in credits and labels at their end.
    private fun titleStart(title: String): String = title.lowercase().filter(Char::isLetterOrDigit).take(TITLE_START_LENGTH)

    private suspend fun fillImportMatches(
        results: Array<Pair<CsvTrack, SongItem>?>,
        importTracks: List<CsvTrack>,
        destination: Destination?,
        provider: ImportSourceType?,
        onProgress: (resolved: Int, total: Int, currentTrack: CsvTrack?, waiting: Boolean) -> Unit,
    ) {
        coroutineScope {
            val playlist = (destination as? Destination.EXISTING)?.playlist
            val cached = provider?.let { earlierMatches(importTracks, it, playlist) }.orEmpty()
            val likedSongs = if (destination == Destination.Favorites) likedSongsByTitle() else emptyMap()
            val answeredSearches = MutableStateFlow(0)
            val progressMutex = Mutex()
            var completed = 0
            var nextIndex = 0
            List(minOf(RESOLVE_CONCURRENCY, importTracks.size)) {
                async {
                    while (true) {
                        ensureActive()
                        val index = progressMutex.withLock { nextIndex++ }
                        if (index >= importTracks.size) break
                        val track = importTracks[index]
                        val cachedSong =
                            cached[CHOSEN_BY_HAND + track.matchKey()]
                                ?: cached[track.matchKey()]?.takeIf {
                                    track.isResolvedLocalReference || track.videoId == it.id || bestTrackMatch(track, listOf(it)) != null
                                }
                        val likedSong =
                            likedSongs[titleStart(track.title)]
                                ?.takeIf { cachedSong == null && track.directReference == null && track.videoId == null }
                                ?.let { bestTrackMatch(track, it) }
                        val song =
                            cachedSong ?: likedSong ?: resolveTrack(track, provider, answeredSearches) {
                                progressMutex.withLock { onProgress(completed, importTracks.size, track, true) }
                            }
                        results[index] =
                            song?.let {
                                val customTitle = track.customTitle?.takeIf(String::isNotBlank)
                                track to
                                    if (customTitle == null) {
                                        it
                                    } else {
                                        it.copy(
                                            title = customTitle,
                                            customTitle = customTitle,
                                            canonicalTitle = it.canonicalTitle ?: it.title,
                                        )
                                    }
                            }
                        progressMutex.withLock {
                            completed++
                            onProgress(completed, importTracks.size, track, false)
                        }
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun importResolvedTracks(
        name: String,
        matches: List<Pair<CsvTrack, SongItem>>,
        destination: Destination,
        provider: ImportSourceType?,
        sourceYouTubePlaylistId: String? = null,
        coverUrl: String? = null,
        onProgress: (imported: Int, total: Int, currentSong: SongItem?) -> Unit = { _, _, _ -> },
    ): Result<ImportResult> {
        val songs = matches.map { it.second }
        val result = importVerbose(name, songs, destination, sourceYouTubePlaylistId, coverUrl, onProgress)
        val playlist = result.getOrNull()?.playlist ?: (result.exceptionOrNull() as? IncompleteImportException)?.playlist
        if (provider != null && playlist != null) {
            val importedIds = database.dao().playlistSongMaps(playlist.id, 0).mapTo(mutableSetOf()) { it.songId }
            database.importTrackMatchDao().upsert(
                matches
                    .filter { it.second.id in importedIds }
                    .map { (track, song) ->
                        ImportTrackMatch(playlist.id, provider.name, track.matchKey(), song.id)
                    }.distinctBy(ImportTrackMatch::trackKey),
            )
        }
        return result
    }

    /**
     * The playlist that an earlier import of [data] created, so that importing it again only adds what is new. Playlists with
     * the same name are told apart by their songs, and [usedPlaylistIds] already belong to others.
     */
    suspend fun earlierImport(
        data: ImportedPlaylistData,
        usedPlaylistIds: Set<String>,
    ): PlaylistEntity? {
        val provider = data.provider?.name ?: return null
        val dao = database.importTrackMatchDao()
        val trackKeys = data.tracks.mapTo(mutableSetOf()) { it.matchKey() }
        return dao
            .importedPlaylists(data.title.trim(), provider)
            .filterNot { it.id in usedPlaylistIds }
            .map { playlist -> playlist to dao.importTrackMatches(playlist.id, provider).count { it.trackKey in trackKeys } }
            .filter { (_, sharedTracks) -> sharedTracks > 0 }
            .maxByOrNull { (_, sharedTracks) -> sharedTracks }
            ?.first
    }

    /** Lets later imports take the [song] that the user added to the playlist for a [track] that no search finds. */
    suspend fun rememberChoice(
        track: MissingImportTrack,
        song: SongItem,
    ) {
        val provider = track.provider ?: return
        val playlistId = track.playlistId ?: return
        database.importTrackMatchDao().upsert(
            listOf(ImportTrackMatch(playlistId, provider, CHOSEN_BY_HAND + track.matchKey, song.id)),
        )
    }

    suspend fun prepareFromInput(
        input: String,
        fallbackTitles: PlaylistImportFallbackTitles? = null,
        onProgress: (loaded: Int, total: Int?) -> Unit = { _, _ -> },
    ): Result<ImportedPlaylistData> =
        try {
            val trimmed = input.trim()
            val data =
                if (UnifiedPlaylistImporter.isYouTubePlaylistInput(trimmed)) {
                    val (title, songs, coverUrl) = loadYouTubePlaylist(trimmed, fallbackTitles?.importedPlaylist).getOrThrow()
                    ImportedPlaylistData(
                        title = title,
                        tracks =
                            songs.map { song ->
                                CsvTrack(song.title, song.artists.joinToString { it.name }, song.id)
                            },
                        source = getString(Res.string.import_source_youtube_music),
                        sourceYouTubePlaylistId = parsePlaylistId(trimmed),
                        coverUrl = coverUrl,
                    )
                } else {
                    UnifiedPlaylistImporter.parseFromInput(trimmed, fallbackTitles, onProgress).getOrThrow()
                }
            if (data.tracks.size > MAX_PLAYLIST_TRACKS) throw ImportException(ImportErrorKey.TooManyTracks)
            if (data.csv == null && data.tracks.isEmpty()) throw ImportException(ImportErrorKey.NoTracksToImport)
            Result.success(data)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }

    suspend fun loadYouTubePlaylist(
        input: String,
        fallbackTitle: String? = null,
    ): Result<Triple<String, List<SongItem>, String?>> =
        try {
            val playlistId = parsePlaylistId(input) ?: throw ImportException(ImportErrorKey.InvalidYouTubeUrl)
            val sections = repository.getPlaylist(playlistId, applyContentFilters = false)
            val items = sections.values.flatten()
            val title =
                items.filterIsInstance<PlaylistItem>().firstOrNull()?.title ?: fallbackTitle ?: getString(Res.string.imported_playlist)
            val coverUrl = items.filterIsInstance<PlaylistItem>().firstOrNull()?.thumbnail
            val songs = sections.playlistSongOccurrences()
            if (songs.isEmpty()) throw ImportException(ImportErrorKey.NoTracksToImport)
            Result.success(Triple(title, songs.take(MAX_PLAYLIST_TRACKS), coverUrl))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }

    suspend fun import(
        name: String,
        songs: List<SongItem>,
        destination: Destination,
        onProgress: (imported: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<ImportResult> = importVerbose(name, songs, destination) { imp, tot, _ -> onProgress(imp, tot) }

    suspend fun importVerbose(
        name: String,
        songs: List<SongItem>,
        destination: Destination,
        sourceYouTubePlaylistId: String? = null,
        coverUrl: String? = null,
        onProgress: (imported: Int, total: Int, currentSong: SongItem?) -> Unit = { _, _, _ -> },
    ): Result<ImportResult> {
        val importSongs = if (destination == Destination.Favorites) songs.distinctBy { it.id } else songs
        var createdRemotePlaylistId: String? = null
        var importedSongCount = 0
        var resumablePlaylist: PlaylistEntity? = null
        return try {
            if (name.isBlank()) throw ImportException(ImportErrorKey.EmptyInput)
            if (songs.isEmpty()) throw ImportException(ImportErrorKey.NoTracksToImport)
            if (destination is Destination.EXISTING && !destination.playlist.isEditable) {
                throw ImportException(ImportErrorKey.Generic)
            }
            val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
            if (destination.isRemote && importSongs.any(SongItem::isLocal)) {
                throw ImportException(ImportErrorKey.LocalFilesRequireLocalPlaylist)
            }

            if (destination == Destination.Favorites) {
                val playlist =
                    PlaylistEntity(
                        id = "favorites",
                        name = name.ifBlank { getString(Res.string.favorites) },
                        isLocal = true,
                    )
                resumablePlaylist = playlist
                val account = SongLikeState.activateCurrentAccount()
                val voteSession = SongLikeState.voteSession(repository, account)
                return SongLikeState.withImportVoteSync {
                    val appendLikes = SongLikeState.captureLikeImporter(importSongs.mapTo(mutableSetOf(), SongItem::id))
                    if (SongLikeState.activateCurrentAccount() != account) throw CancellationException("YouTube account changed")
                    val songsToLike = importSongs.filterNot { SongLikeState.isLiked(it.id) }
                    // The first song counts as the last one that was liked, which keeps the order of the source.
                    val importedAt = Clock.System.now()
                    val likedAt =
                        importSongs.withIndex().associate { (index, song) ->
                            song.id to (importedAt - index.milliseconds).toLocalDateTime(TimeZone.UTC)
                        }

                    val persistedLikes = mutableListOf<SongItem>()
                    try {
                        suspend fun persistLikedSong(song: SongItem) {
                            database.useWriterConnection { connection ->
                                connection.immediateTransaction {
                                    persistSongToFavorites(song, likedAt.getValue(song.id), isNewLike = true)
                                }
                            }
                            importedSongCount++
                            persistedLikes += song
                            onProgress(importedSongCount, importSongs.size, song)
                        }

                        val pendingIds = songsToLike.mapTo(mutableSetOf(), SongItem::id)
                        importSongs.filter { it.id !in pendingIds }.forEach { song ->
                            database.useWriterConnection { connection ->
                                connection.immediateTransaction { persistSongToFavorites(song, now, isNewLike = false) }
                            }
                        }
                        val remoteSongs = songsToLike.filterNot(SongItem::isLocal)
                        val remoteById = remoteSongs.associateBy(SongItem::id)
                        if (SongLikeState.activateCurrentAccount() != account) throw CancellationException("YouTube account changed")
                        val voteResult =
                            repository.likeVideos(remoteSongs.map(SongItem::id), voteSession) { id ->
                                remoteById[id]?.let { persistLikedSong(it) }
                            }
                        if (!voteResult.authenticated) remoteSongs.forEach { persistLikedSong(it) }
                        songsToLike.filter(SongItem::isLocal).forEach { persistLikedSong(it) }
                        val failedSongCount = if (voteResult.authenticated) remoteSongs.size - voteResult.succeededIds.size else 0
                        if (failedSongCount > 0) {
                            return@withImportVoteSync Result.failure(
                                IncompleteImportException(playlist, importedSongCount, failedSongCount, null),
                            )
                        }
                        Result.success(ImportResult(playlist, importedSongCount))
                    } finally {
                        appendLikes(persistedLikes)
                    }
                }
            }

            val session = repository.playbackTrackingSession()
            val firstThumbnail = importSongs.firstOrNull { !it.thumbnail.isNullOrBlank() }?.thumbnail
            var playlist =
                when (destination) {
                    Destination.NewLocal -> {
                        PlaylistEntity(
                            name = name.trim(),
                            isLocal = true,
                            bookmarkedAt = now,
                            createdAt = now,
                            lastUpdateTime = now,
                            thumbnailUrl = coverUrl?.takeIf(String::isNotBlank) ?: firstThumbnail,
                            customThumbnailUrl = coverUrl?.takeIf(String::isNotBlank),
                            remoteSongCount = importSongs.size,
                        )
                    }

                    Destination.NewSynced -> {
                        val remoteId = repository.createPlaylist(name).getOrThrow().removePrefix("VL")
                        createdRemotePlaylistId = remoteId
                        PlaylistEntity(
                            name = name.trim(),
                            browseId = remoteId,
                            bookmarkedAt = now,
                            createdAt = now,
                            lastUpdateTime = now,
                            isEditable = true,
                            isAutoSync = true,
                            isLocal = false,
                            thumbnailUrl = coverUrl?.takeIf(String::isNotBlank) ?: firstThumbnail,
                            customThumbnailUrl = coverUrl?.takeIf(String::isNotBlank),
                            remoteSongCount = importSongs.size,
                        )
                    }

                    is Destination.EXISTING -> {
                        destination.playlist
                    }

                    Destination.Favorites -> {
                        error("Favorites handled above")
                    }
                }

            suspend fun currentDestination(): PlaylistEntity =
                database.dao().findPlaylistEntity(playlist.id)?.takeIf {
                    it.id == playlist.id && it.isEditable && it.isLocal == playlist.isLocal && it.browseId == playlist.browseId
                } ?: throw ImportException(ImportErrorKey.Generic)

            val remoteId = playlist.browseId?.removePrefix("VL")?.takeUnless { playlist.isLocal }
            resumablePlaylist = playlist.takeIf { remoteId != null || destination is Destination.EXISTING }
            val remoteCounts =
                if (shouldLoadRemotePlaylistSongs(remoteId, createdRemotePlaylistId)) {
                    remoteSongCounts(requireNotNull(remoteId)).toMutableMap()
                } else {
                    mutableMapOf()
                }
            val requestedCounts = mutableMapOf<String, Int>()

            fun nextOccurrence(song: SongItem): Int = (requestedCounts.getOrElse(song.id) { 0 } + 1).also { requestedCounts[song.id] = it }
            if (remoteId == null) {
                val batchSize = 250
                importSongs.chunked(batchSize).forEachIndexed { batchIndex, chunk ->
                    var committedCount = 0
                    database.useWriterConnection { connection ->
                        connection.immediateTransaction {
                            // Matching can outlive a rename or deletion. Never write the original destination back.
                            if (destination is Destination.EXISTING) {
                                playlist = currentDestination()
                            } else if (batchIndex == 0) {
                                database.dao().upsert(playlist)
                            }
                            var nextPosition = database.dao().nextPlaylistPosition(playlist.id)
                            chunk.forEach { song ->
                                if (persistSong(playlist, song, nextPosition, nextOccurrence(song))) {
                                    committedCount++
                                    nextPosition++
                                }
                            }
                        }
                    }
                    importedSongCount += committedCount
                    resumablePlaylist = playlist
                    onProgress(importedSongCount, importSongs.size, chunk.lastOrNull())
                }
            } else {
                if (destination is Destination.EXISTING) {
                    playlist = currentDestination()
                } else {
                    database.dao().upsert(playlist)
                }
                val originalRemoteCounts = remoteCounts.toMap()
                val selectedIds = importSongs.map { it.id }
                if (sourceYouTubePlaylistId != null && selectedIds.none { it in remoteCounts }) {
                    val sourceSongs = mutableListOf<SongItem>()
                    try {
                        repository.getPlaylistPages(sourceYouTubePlaylistId, applyContentFilters = false).collect { page ->
                            sourceSongs.addAll(page.sections.playlistSongOccurrences())
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        sourceSongs.clear()
                    }
                    if (sourceSongs.map { it.id } == selectedIds) {
                        val copied = repository.addPlaylistToPlaylist(remoteId, sourceYouTubePlaylistId, session)
                        if (copied.isSuccess) {
                            remoteCounts.putAll(selectedIds.groupingBy { it }.eachCount())
                        } else {
                            remoteCounts.clear()
                            remoteCounts.putAll(remoteSongCounts(remoteId))
                        }
                    }
                }
                var failedSongCount = 0
                var firstFailure: Throwable? = null
                importSongs.forEach { song ->
                    val occurrence = nextOccurrence(song)
                    val addedRemotely = remoteCounts.getOrElse(song.id) { 0 } < occurrence
                    if (addedRemotely) {
                        val addResult = addRemoteSong(remoteId, song.id, occurrence, session)
                        if (addResult.isFailure) {
                            failedSongCount++
                            if (firstFailure == null) firstFailure = addResult.exceptionOrNull()
                            onProgress(importedSongCount, importSongs.size, song)
                            return@forEach
                        }
                        remoteCounts[song.id] = occurrence
                    }
                    val persisted =
                        database.useWriterConnection { connection ->
                            connection.immediateTransaction {
                                if (destination is Destination.EXISTING) playlist = currentDestination()
                                persistSong(
                                    playlist,
                                    song,
                                    occurrence = occurrence,
                                )
                            }
                        }
                    if (persisted || originalRemoteCounts.getOrElse(song.id) { 0 } < occurrence) importedSongCount++
                    onProgress(importedSongCount, importSongs.size, song)
                }
                if (failedSongCount > 0) {
                    return Result.failure(
                        IncompleteImportException(
                            playlist = playlist,
                            importedSongCount = importedSongCount,
                            failedSongCount = failedSongCount,
                            cause = firstFailure,
                        ),
                    )
                }
            }
            Result.success(ImportResult(playlist, importedSongCount))
        } catch (error: CancellationException) {
            val partial = resumablePlaylist
            if (partial != null) throw CancelledImportException(partial, importedSongCount, error)
            throw error
        } catch (error: Exception) {
            val partial = resumablePlaylist
            Result.failure(
                if (partial != null && error !is IncompleteImportException) {
                    IncompleteImportException(
                        playlist = partial,
                        importedSongCount = importedSongCount,
                        failedSongCount = (importSongs.size - importedSongCount).coerceAtLeast(1),
                        cause = error,
                    )
                } else {
                    error
                },
            )
        } finally {
            // Earlier batches stay committed even if a later batch fails or the import is cancelled.
            val local = resumablePlaylist
            if (local?.isLocal == true && importedSongCount > 0) {
                withContext(NonCancellable) { PlaylistChanges.notifyChanged(local.id) }
            }
        }
    }

    private suspend fun resolveTrack(
        track: CsvTrack,
        provider: ImportSourceType?,
        answeredSearches: MutableStateFlow<Int>,
        onWaiting: suspend () -> Unit,
    ): SongItem? {
        if (track.isResolvedLocalReference) {
            val uri = track.directReference ?: return null
            return SongItem(
                id = uri,
                title = track.title,
                thumbnail = null,
                artists =
                    track.artist
                        .takeIf(String::isNotBlank)
                        ?.let { listOf(ArtistTiny(null, it)) }
                        .orEmpty(),
                album = null,
                endpointParams = uri,
                isLocal = true,
            )
        }
        val searchQueries = resolutionSearchQueries(track, provider)
        if (searchQueries.isEmpty()) return null
        var ownFailures = 0
        var unansweredFailures = 0
        var answeredAtFailure = answeredSearches.value
        while (true) {
            try {
                return resolveSongByVideoIdOrFallback(
                    track.videoId,
                    metadataLookup = { videoId -> repository.getSongMetadata(videoId) },
                ) {
                    for (searchQuery in searchQueries) {
                        val match =
                            bestTrackMatch(
                                track,
                                repository
                                    .searchFiltered(
                                        searchQuery,
                                        SearchFilter.SONG,
                                        allowOfflineFallback = false,
                                    ).items
                                    .filterIsInstance<SongItem>(),
                            )
                        if (match != null) return@resolveSongByVideoIdOrFallback match
                    }
                    null
                }.also { answeredSearches.update { it + 1 } }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Answers for other songs show that only this search fails, and so does a plain query when no other song is
                // searched. Without any answer, YouTube Music is out of reach or refuses every search, which has nothing to do
                // with the song.
                val answered = answeredSearches.value
                val plainQueryTells = ownFailures > 0 || unansweredFailures + 1 >= FAILURES_BEFORE_WAITING
                if (answered != answeredAtFailure || (plainQueryTells && answersPlainQuery())) {
                    ownFailures++
                    unansweredFailures = 0
                } else {
                    ownFailures = 0
                    unansweredFailures++
                }
                answeredAtFailure = answered
                if (ownFailures == RESOLVE_ATTEMPTS) {
                    Logger.w("PlaylistImport", "Skipped a song whose search kept failing", error)
                    return null
                }
                if (unansweredFailures == RESOLVE_ATTEMPTS_WITHOUT_ANSWER) throw ImportException(ImportErrorKey.ResolutionFailed, error)
                if (unansweredFailures == FAILURES_BEFORE_WAITING) Logger.w("PlaylistImport", "YouTube Music does not answer", error)
                if (unansweredFailures >= FAILURES_BEFORE_WAITING) onWaiting()
                val retryDelay = RESOLVE_RETRY_DELAY_MILLIS shl (ownFailures + unansweredFailures - 1)
                delay(retryDelay.coerceAtMost(RESOLVE_MAX_RETRY_DELAY_MILLIS).milliseconds)
            }
        }
    }

    private suspend fun answersPlainQuery(): Boolean =
        try {
            repository.searchFiltered(PLAIN_QUERY, SearchFilter.SONG, allowOfflineFallback = false)
            true
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            false
        }

    private suspend fun remoteSongCounts(playlistId: String): Map<String, Int> {
        val counts = mutableMapOf<String, Int>()
        repository.getPlaylistPages(playlistId, applyContentFilters = false).collect { page ->
            page.sections.playlistSongOccurrences().forEach { song -> counts[song.id] = counts.getOrElse(song.id) { 0 } + 1 }
        }
        return counts
    }

    private suspend fun addRemoteSong(
        playlistId: String,
        songId: String,
        occurrence: Int,
        session: PlaybackTrackingSession,
    ): Result<Unit> {
        var failure: Result<Unit> = repository.addToPlaylist(playlistId, songId, session = session)
        repeat(REMOTE_ADD_RETRIES) { attempt ->
            if (failure.isSuccess) return failure
            val remoteCounts =
                try {
                    Result.success(remoteSongCounts(playlistId))
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Result.failure(error)
                }
            if ((remoteCounts.getOrNull()?.get(songId) ?: 0) >= occurrence) return Result.success(Unit)
            if (!shouldRetryRemoteAdd(attempt, remoteCounts.isSuccess)) return failure
            delay((REMOTE_ADD_RETRY_DELAY_MILLIS * (attempt + 1)).milliseconds)
            failure = repository.addToPlaylist(playlistId, songId, session = session)
        }
        return failure
    }

    private suspend fun persistSong(
        playlist: PlaylistEntity,
        song: SongItem,
        nextPosition: Int? = null,
        occurrence: Int,
    ): Boolean {
        val dao = database.dao()
        val existing = persistImportedTitle(song)
        if (dao.checkInPlaylist(playlist.id, song.id) >= occurrence) return false
        if (existing == null) {
            dao.upsert(song.toEntity())
            storeMissingArtists(song)
        }
        dao.insert(
            PlaylistSongMap(
                playlistId = playlist.id,
                songId = song.id,
                position =
                    nextPosition ?: dao.nextPlaylistPosition(playlist.id),
            ),
        )
        dao.updatePlaylistLastUpdated(playlist.id)
        return true
    }

    private suspend fun persistImportedTitle(song: SongItem): SongEntity? {
        val dao = database.dao()
        val existing = dao.getSongById(song.id)?.song ?: return null
        val customTitle = song.customTitle?.takeIf(String::isNotBlank)
        return if (existing.customTitle == null && customTitle != null) {
            existing.copy(customTitle = customTitle).also { dao.upsert(it) }
        } else {
            existing
        }
    }

    private suspend fun persistSongToFavorites(
        song: SongItem,
        now: LocalDateTime,
        isNewLike: Boolean,
    ) {
        val dao = database.dao()
        val existing = persistImportedTitle(song)
        val entity =
            existing?.copy(
                title = song.canonicalTitle ?: song.title,
                duration = song.duration?.toInt() ?: existing.duration,
                thumbnailUrl = song.thumbnail ?: existing.thumbnailUrl,
                albumId = song.album?.id ?: existing.albumId,
                albumName = song.album?.name ?: existing.albumName,
                explicit = song.isExplicit,
                explicitness = song.artworkExplicitness,
                inLibrary = if (isNewLike) now else existing.inLibrary ?: now,
                liked = true,
                likedDate = if (isNewLike) now else existing.likedDate ?: now,
                isLocal = song.isLocal,
            ) ?: song.toEntity().copy(
                inLibrary = now,
                liked = true,
                likedDate = now,
            )
        dao.upsert(entity)
        storeMissingArtists(song)
    }

    private suspend fun storeMissingArtists(song: SongItem) {
        val dao = database.dao()
        song.artists.forEachIndexed { index, artist ->
            val artistId = artist.id ?: ArtistEntity.generateArtistId()
            if (dao.getArtistById(artistId) == null) {
                dao.upsert(
                    ArtistEntity(id = artistId, name = artist.name, thumbnailUrl = artist.thumbnail, isLocal = artist.id == null),
                )
            }
            dao.upsert(SongArtistMap(song.id, artistId, index))
        }
    }

    sealed interface Destination {
        val isRemote: Boolean get() = this == NewSynced || (this is EXISTING && !playlist.isLocal)

        data object NewLocal : Destination

        data object NewSynced : Destination

        data object Favorites : Destination

        data class EXISTING(
            val playlist: PlaylistEntity,
        ) : Destination
    }

    data class ImportResult(
        val playlist: PlaylistEntity,
        val importedSongCount: Int,
    )

    class CancelledImportException(
        val playlist: PlaylistEntity,
        val importedSongCount: Int,
        override val cause: CancellationException,
    ) : CancellationException("Playlist import cancelled")

    class IncompleteImportException(
        val playlist: PlaylistEntity,
        val importedSongCount: Int,
        val failedSongCount: Int,
        cause: Throwable?,
    ) : Exception(cause?.message, cause)

    /** YouTube Music stopped answering after [matches] were found. */
    class InterruptedResolutionException(
        val matches: List<Pair<CsvTrack, SongItem>>,
        cause: Throwable?,
    ) : ImportException(ImportErrorKey.ResolutionFailed, cause) {
        /** The error to report once [matches] were saved as [result]. */
        fun incompleteImport(
            result: ImportResult,
            trackCount: Int,
        ) = IncompleteImportException(result.playlist, result.importedSongCount, trackCount - matches.size, this)
    }

    data class CsvTrack(
        val title: String,
        val artist: String,
        val videoId: String?,
        val directReference: String? = null,
        val isResolvedLocalReference: Boolean = false,
        val album: String = "",
        val durationSeconds: Long? = null,
        val customTitle: String? = null,
    ) {
        /** Tells an import which tracks earlier ones matched. */
        internal fun matchKey(): String {
            val identity = listOfNotNull(title.trim().lowercase(), artist.trim().lowercase(), directReference.orEmpty(), videoId)
            val albumIdentity = album.trim().lowercase().takeIf(String::isNotEmpty)
            return (identity + if (albumIdentity == null) emptyList() else listOf("album", albumIdentity)).joinToString("\u0000")
        }
    }

    companion object {
        const val MAX_CSV_CHARACTERS = 50 * 1024 * 1024
        const val MAX_PLAYLIST_TRACKS = 100_000
        private const val RESOLVE_CONCURRENCY = 4
        private const val RESOLVE_ATTEMPTS = 5

        // Covers about half an hour with the delays below.
        private const val RESOLVE_ATTEMPTS_WITHOUT_ANSWER = 37
        private const val FAILURES_BEFORE_WAITING = 4
        private const val PLAIN_QUERY = "a"
        private const val TITLE_START_LENGTH = 3
        private const val CHOSEN_BY_HAND = "chosen\u0000"
        private const val RESOLVE_RETRY_DELAY_MILLIS = 500L
        private const val RESOLVE_MAX_RETRY_DELAY_MILLIS = 60_000L
        private const val REMOTE_ADD_RETRIES = 2
        private const val REMOTE_ADD_RETRY_DELAY_MILLIS = 500L

        internal fun shouldRetryRemoteAdd(
            attempt: Int,
            verificationSucceeded: Boolean,
        ): Boolean = verificationSucceeded && attempt < REMOTE_ADD_RETRIES

        internal fun shouldLoadRemotePlaylistSongs(
            remoteId: String?,
            createdRemotePlaylistId: String?,
        ): Boolean = remoteId != null && createdRemotePlaylistId == null

        fun parsePlaylistId(input: String): String? {
            val trimmed = input.trim()
            val fromQuery = Regex("[?&]list=([^&#]+)").find(trimmed)?.groupValues?.get(1)
            return (fromQuery ?: trimmed.takeIf { it.matches(Regex("[A-Za-z0-9_-]{10,}")) })?.removePrefix("VL")
        }

        fun isLocalReference(input: String): Boolean {
            val value = input.trim()
            if (value.startsWith("//") || value.startsWith("\\\\") || value.startsWith("/") || value.startsWith("\\")) {
                return true
            }
            if (value.length >= 3 && value[0].isLetter() && value[1] == ':' && value[2] in setOf('\\', '/')) return true
            val scheme = uriScheme(value)
            return scheme == null || scheme.equals("file", ignoreCase = true)
        }

        private val FEATURE_CREDIT =
            Regex(
                """\s*[(\[](?:(?:feat\.?|ft\.?|featuring|with)\s|part\.\s(?!\d))[^)\]]*[)\]]|\s+(?:feat\.?|ft\.?|featuring)\s.*$""",
                RegexOption.IGNORE_CASE,
            )

        private val REMASTER_LABEL =
            Regex(
                """\s*[-(\[]\s*(?:\d{4}[\s-]*)?(?:digital\s+)?""" +
                    """(?:(?:re)?master(?:ed)?|remasterizad[ao])(?:\s+\d{4})?(?:\s+version)?[)\]]?$""",
                RegexOption.IGNORE_CASE,
            )

        private val BRACKETED = Regex("""\s*[(\[（][^()\[\]（）]*[)\]）]""")

        private val OTHER_VERSION = Regex("""\b(?:remix|mix|edit|version|live)\b""", RegexOption.IGNORE_CASE)

        private val LEADING_ARTICLE = Regex("""^\s*the\s+(?=\S)""", RegexOption.IGNORE_CASE)

        private val ARTIST_CREDIT_SEPARATOR =
            Regex("""\s*(?:,|&|\+|/|;|\b(?:featuring|feat|ft|with|vs|and|x)\b\.?)\s*""", RegexOption.IGNORE_CASE)

        internal fun bestTrackMatch(
            track: CsvTrack,
            candidates: List<SongItem>,
        ): SongItem? {
            fun normalized(value: String): String = value.lowercase().filter(Char::isLetterOrDigit)

            // YouTube Music titles credit guests ("Starboy (feat. Daft Punk)") that Spotify lists as co-artists.
            fun normalizedTitle(value: String): String = normalized(value.replace(FEATURE_CREDIT, ""))
            val title = normalizedTitle(track.title)
            if (title.isEmpty()) return null

            fun normalizedName(value: String): String = normalized(value.replace(LEADING_ARTICLE, ""))

            fun normalizedArtist(value: String): String = value.split(ARTIST_CREDIT_SEPARATOR).joinToString(",") { normalizedName(it) }
            val artist = normalized(track.artist)
            val sourceNames = track.artist.split(',').map(::normalizedName)
            val sourceArtists = ",${normalizedArtist(track.artist)},"
            val album = normalized(track.album)

            // Services label remasters of the same recording differently.
            fun recordingTitle(value: String): String = normalized(value.replace(FEATURE_CREDIT, "").replace(REMASTER_LABEL, ""))
            val recording = recordingTitle(track.title)

            // The wording of a guest credit follows the content language ("part. Sia", "con Sia"), so the guest's name identifies it.
            fun titleWithoutGuests(song: SongItem): String {
                val guests = sourceNames.filter { name -> name.length >= 2 && song.artists.none { normalizedName(it.name) == name } }
                return song.title.replace(BRACKETED) { group ->
                    val text = normalized(group.value)
                    if (guests.any { it in text } && !OTHER_VERSION.containsMatchIn(group.value)) "" else group.value
                }
            }
            return candidates
                .filter { song ->
                    (normalizedTitle(song.title) == title || recordingTitle(titleWithoutGuests(song)) == recording) &&
                        (
                            artist.isEmpty() || normalized(song.artists.joinToString { it.name }) == artist ||
                                song.artists.any { normalizedName(it.name) in sourceNames } ||
                                // Preserve commas within names without matching substrings of other artists.
                                song.artists.any {
                                    normalized(it.name).length >= 3 && ",${normalizedArtist(it.name)}," in sourceArtists
                                }
                        ) &&
                        (
                            track.durationSeconds == null || song.duration == null ||
                                abs(track.durationSeconds - song.duration) <= 5
                        )
                }.sortedWith(
                    compareByDescending<SongItem> { album.isNotEmpty() && normalized(it.album?.name.orEmpty()) == album }
                        .thenByDescending { normalizedTitle(it.title) == title }
                        .thenBy { song ->
                            track.durationSeconds?.let { duration -> song.duration?.let { abs(duration - it) } } ?: Long.MAX_VALUE
                        },
                ).firstOrNull()
        }

        internal fun resolutionSearchQuery(track: CsvTrack): String? {
            if (
                track.directReference != null &&
                (isLocalReference(track.directReference) || track.title.isBlank() || track.artist.isBlank())
            ) {
                return null
            }
            return listOf(track.title, track.artist, track.album).filter(String::isNotBlank).joinToString(" ")
        }

        internal fun resolutionSearchQueries(
            track: CsvTrack,
            provider: ImportSourceType?,
        ): List<String> {
            val primary = resolutionSearchQuery(track) ?: return emptyList()
            if (provider != ImportSourceType.SPOTIFY || track.album.isBlank()) return listOf(primary)
            val withoutAlbum = listOf(track.title, track.artist).filter(String::isNotBlank).joinToString(" ")
            return listOf(primary, withoutAlbum).distinct()
        }

        fun parseCsv(
            text: String,
            resolveLocalReference: (String) -> String? = { null },
        ): List<CsvTrack> {
            val csv = CsvPlaylist.parse(text)
            return if (csv.rows.isEmpty()) emptyList() else csv.tracks(csv.guessMapping(), resolveLocalReference)
        }
    }
}
