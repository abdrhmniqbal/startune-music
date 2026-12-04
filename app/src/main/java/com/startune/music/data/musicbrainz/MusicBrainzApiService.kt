package com.startune.music.data.musicbrainz

import com.startune.music.data.lastfm.LastFmArtistBio
import java.net.URLDecoder
import android.os.SystemClock
import com.startune.music.BuildConfig
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class MusicBrainzMatch(
    val recordingId: String,
    val releaseId: String?,
    val artistId: String?,
    val title: String,
    val artist: String,
    val album: String,
    val year: Int,
    val durationMs: Long?,
    val score: Int,
    val disambiguation: String?
)

data class MusicBrainzArtist(
    /** MusicBrainz ID, the key Last.fm's artist.getInfo accepts instead of a name. */
    val mbid: String,
    val name: String,
    /** Person, Group, Orchestra, Choir, Character, Other, or null. */
    val type: String?,
    val country: String?,
    /** Short distinguisher, e.g. "South Korean singer". */
    val disambiguation: String?,
    val score: Int
)

@Singleton
class MusicBrainzApiService @Inject constructor(
    baseClient: OkHttpClient
) {
    private val client = baseClient.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Startune Music/${BuildConfig.VERSION_NAME} " +
                            "(https://github.com/abdrhmniqbal/startune-music)"
                    )
                    .header("Accept", "application/json")
                    .build()
            )
        }
        .build()
    private val requestMutex = Mutex()
    private var lastRequestStartedAt = 0L

    suspend fun searchRecording(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long?
    ): List<MusicBrainzMatch> = requestMutex.withLock {
        val elapsed = SystemClock.elapsedRealtime() - lastRequestStartedAt
        if (elapsed in 0 until MIN_REQUEST_INTERVAL_MS) {
            delay(MIN_REQUEST_INTERVAL_MS - elapsed)
        }
        lastRequestStartedAt = SystemClock.elapsedRealtime()

        val query = buildRecordingQuery(title, artist, album)
        val url = API_ROOT.toHttpUrl().newBuilder()
            .addPathSegment("recording")
            .addQueryParameter("query", query)
            .addQueryParameter("fmt", "json")
            .addQueryParameter("limit", MAX_RESULTS.toString())
            .build()
        val request = Request.Builder().url(url).get().build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("MusicBrainz returned HTTP ${response.code}")
            }
            parseSearchResponse(
                json = JSONObject(response.body.string()),
                expectedTitle = title,
                expectedArtist = artist,
                expectedAlbum = album,
                expectedDurationMs = durationMs
            )
        }
    }

    /**
     * Searches artists by name, for pinning a shared name (BIBI) to one
     * identity. Shares the recording search's throttle and User-Agent.
     * Returns raw candidates; the repository filters to real performers.
     */
    suspend fun searchArtists(name: String): List<MusicBrainzArtist> = requestMutex.withLock {
        val elapsed = SystemClock.elapsedRealtime() - lastRequestStartedAt
        if (elapsed in 0 until MIN_REQUEST_INTERVAL_MS) {
            delay(MIN_REQUEST_INTERVAL_MS - elapsed)
        }
        lastRequestStartedAt = SystemClock.elapsedRealtime()

        val url = API_ROOT.toHttpUrl().newBuilder()
            .addPathSegment("artist")
            .addQueryParameter("query", "artist:\"${escapeLucene(name)}\"")
            .addQueryParameter("fmt", "json")
            .addQueryParameter("limit", MAX_RESULTS.toString())
            .build()
        val request = Request.Builder().url(url).get().build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("MusicBrainz returned HTTP ${response.code}")
            }
            parseArtistSearchResponse(JSONObject(response.body.string()))
        }
    }


    /**
     * Resolves an artist's English Wikipedia biography and portrait from a
     * MusicBrainz artist ID via `url-rels` -> Wikipedia / Wikidata sitelinks.
     * Used as a free, keyless fallback when Last.fm's `artist.getInfo` proxy
     * is unavailable (e.g. HTTP 403 Pro Required).
     */
    suspend fun fetchArtistBioByMbid(mbid: String): LastFmArtistBio? {
        val (wikipediaTitle, wikidataId) = fetchArtistWikiLinks(mbid)
        val resolvedTitle = wikipediaTitle
            ?: wikidataId?.let { fetchEnglishWikipediaTitleFromWikidata(it) }
            ?: return null
        return fetchWikipediaBioByTitle(resolvedTitle, requireMusicContext = false)
    }

    /**
     * Direct English Wikipedia lookup by artist name, guarded by a music-context
     * check and disambiguation rejection so non-music articles are never saved.
     */
    suspend fun fetchArtistBioByName(artistName: String): LastFmArtistBio? {
        val trimmed = artistName.trim()
        if (trimmed.isBlank()) return null
        return fetchWikipediaBioByTitle(trimmed, requireMusicContext = true)
    }

    private suspend fun fetchArtistWikiLinks(mbid: String): Pair<String?, String?> = requestMutex.withLock {
        val elapsed = SystemClock.elapsedRealtime() - lastRequestStartedAt
        if (elapsed in 0 until MIN_REQUEST_INTERVAL_MS) {
            delay(MIN_REQUEST_INTERVAL_MS - elapsed)
        }
        lastRequestStartedAt = SystemClock.elapsedRealtime()

        val url = API_ROOT.toHttpUrl().newBuilder()
            .addPathSegment("artist")
            .addPathSegment(mbid)
            .addQueryParameter("inc", "url-rels")
            .addQueryParameter("fmt", "json")
            .build()
        val request = Request.Builder().url(url).get().build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withLock null to null
            parseWikiLinksFromArtistRelations(JSONObject(response.body.string()))
        }
    }

    private fun fetchEnglishWikipediaTitleFromWikidata(wikidataId: String): String? {
        val url = WIKIDATA_API_ROOT.toHttpUrl().newBuilder()
            .addQueryParameter("action", "wbgetentities")
            .addQueryParameter("ids", wikidataId)
            .addQueryParameter("props", "sitelinks")
            .addQueryParameter("sitefilter", "enwiki")
            .addQueryParameter("format", "json")
            .build()
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val json = JSONObject(response.body.string())
            return json.optJSONObject("entities")
                ?.optJSONObject(wikidataId)
                ?.optJSONObject("sitelinks")
                ?.optJSONObject("enwiki")
                ?.optString("title")
                ?.takeIf { it.isNotBlank() }
        }
    }

    private fun fetchWikipediaBioByTitle(
        title: String,
        requireMusicContext: Boolean
    ): LastFmArtistBio? {
        val url = WIKIPEDIA_API_ROOT.toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("prop", "extracts|pageimages|pageprops")
            .addQueryParameter("exintro", "1")
            .addQueryParameter("explaintext", "1")
            .addQueryParameter("pithumbsize", "500")
            .addQueryParameter("redirects", "1")
            .addQueryParameter("titles", title)
            .addQueryParameter("format", "json")
            .build()
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return parseWikipediaBioResponse(
                json = JSONObject(response.body.string()),
                requireMusicContext = requireMusicContext
            )
        }
    }

    companion object {
        private const val WIKIDATA_API_ROOT = "https://www.wikidata.org/w/api.php"
        private const val WIKIPEDIA_API_ROOT = "https://en.wikipedia.org/w/api.php"

        private val MUSIC_CONTEXT_KEYWORDS = listOf(
            "singer", "band", "girl group", "boy band", "musical group", "music group",
            "musician", "rapper", "songwriter", "composer", "record producer", "dj",
            "vocalist", "guitarist", "pianist", "drummer", "hip hop", "k-pop", "j-pop",
            "pop group", "rock group", "duo", "trio", "quartet", "orchestra",
            "recording artist", "discography", "studio album", "record label"
        )

        internal fun parseWikiLinksFromArtistRelations(json: JSONObject): Pair<String?, String?> {
            val relations = json.optJSONArray("relations") ?: return null to null
            var wikipediaTitle: String? = null
            var wikidataId: String? = null
            for (i in 0 until relations.length()) {
                val rel = relations.optJSONObject(i) ?: continue
                val type = rel.optString("type")
                val resource = rel.optJSONObject("url")?.optString("resource").orEmpty()
                if (resource.isBlank()) continue
                if (type == "wikipedia" && wikipediaTitle == null &&
                    resource.contains("en.wikipedia.org/wiki/", ignoreCase = true)
                ) {
                    val rawTitle = resource.substringAfter("/wiki/").substringBefore("#").substringBefore("?")
                    if (rawTitle.isNotBlank()) {
                        wikipediaTitle = URLDecoder.decode(rawTitle, "UTF-8").replace('_', ' ')
                    }
                } else if (type == "wikidata" && wikidataId == null) {
                    val qid = resource.substringAfterLast('/').substringBefore("?")
                    if (qid.startsWith("Q") && qid.length > 1) {
                        wikidataId = qid
                    }
                }
            }
            return wikipediaTitle to wikidataId
        }

        internal fun parseWikipediaBioResponse(
            json: JSONObject,
            requireMusicContext: Boolean
        ): LastFmArtistBio? {
            val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return null
            val keys = pages.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key == "-1") continue
                val page = pages.optJSONObject(key) ?: continue
                if (page.has("missing")) continue
                val props = page.optJSONObject("pageprops")
                if (props?.has("disambiguation") == true) return null
                val rawExtract = page.optString("extract").trim()
                if (rawExtract.isBlank()) continue
                if (requireMusicContext) {
                    val shortDesc = props?.optString("wikibase-shortdesc").orEmpty()
                    val haystack = (shortDesc + "\n" + rawExtract.take(400)).lowercase()
                    if (MUSIC_CONTEXT_KEYWORDS.none { it in haystack }) return null
                }
                val cleaned = trimBioForDisplay(rawExtract)
                if (cleaned.isBlank()) continue
                val imageUrl = page.optJSONObject("thumbnail")
                    ?.optString("source")
                    ?.takeIf { it.isNotBlank() }
                return LastFmArtistBio(bio = cleaned, imageUrl = imageUrl)
            }
            return null
        }


        private const val MAX_BIO_CHARS = 550

        /**
         * Keeps biographies concise (at most 2 paragraphs and ~550 characters,
         * trimmed at a sentence boundary) so long Wikipedia intros stay easy
         * to read on Artist Detail.
         */
        internal fun trimBioForDisplay(raw: String): String {
            val normalized = raw
                .replace("\r\n", "\n")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
            if (normalized.isBlank()) return ""
            val paragraphs = normalized.split("\n\n")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(2)
            val combined = paragraphs.joinToString("\n\n")
            if (combined.length <= MAX_BIO_CHARS) return combined
            val window = combined.substring(0, MAX_BIO_CHARS)
            val sentenceEnd = maxOf(
                window.lastIndexOf(". "),
                window.lastIndexOf("! "),
                window.lastIndexOf("? "),
                window.lastIndexOf(".\n")
            )
            return if (sentenceEnd >= MAX_BIO_CHARS / 2) {
                window.substring(0, sentenceEnd + 1).trim()
            } else {
                val lastSpace = window.lastIndexOf(' ')
                (if (lastSpace > 0) window.substring(0, lastSpace) else window).trimEnd(',', ';', ':') + "…"
            }
        }

        private const val API_ROOT = "https://musicbrainz.org/ws/2/"
        private const val MAX_RESULTS = 8
        private const val MIN_REQUEST_INTERVAL_MS = 1_100L

        internal fun buildRecordingQuery(title: String, artist: String, album: String?): String {
            val terms = mutableListOf(
                "recording:\"${escapeLucene(title)}\"",
                "artist:\"${escapeLucene(artist)}\""
            )
            album?.takeIf { it.isNotBlank() && !it.equals("Unknown Album", ignoreCase = true) }
                ?.let { terms += "release:\"${escapeLucene(it)}\"" }
            return terms.joinToString(" AND ")
        }

        private fun escapeLucene(value: String): String = buildString(value.length) {
            value.trim().forEach { char ->
                if (char in LUCENE_SPECIAL_CHARS) append('\\')
                append(char)
            }
        }

        private val LUCENE_SPECIAL_CHARS = setOf(
            '+', '-', '&', '|', '!', '(', ')', '{', '}', '[', ']', '^', '"', '~', '*', '?', ':', '\\', '/'
        )

        internal fun parseArtistSearchResponse(json: JSONObject): List<MusicBrainzArtist> {
            val artists = json.optJSONArray("artists") ?: JSONArray()
            return (0 until artists.length()).mapNotNull { index ->
                val artist = artists.optJSONObject(index) ?: return@mapNotNull null
                val mbid = artist.optString("id").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val name = artist.optString("name").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                MusicBrainzArtist(
                    mbid = mbid,
                    name = name,
                    type = artist.optString("type").takeIf { it.isNotBlank() },
                    country = artist.optString("country").takeIf { it.isNotBlank() },
                    disambiguation = artist.optString("disambiguation").takeIf { it.isNotBlank() },
                    score = artist.optInt("score", 0)
                )
            }
        }

        internal fun parseSearchResponse(
            json: JSONObject,
            expectedTitle: String,
            expectedArtist: String,
            expectedAlbum: String?,
            expectedDurationMs: Long?
        ): List<MusicBrainzMatch> {
            val recordings = json.optJSONArray("recordings") ?: JSONArray()
            return (0 until recordings.length()).mapNotNull { index ->
                val recording = recordings.optJSONObject(index) ?: return@mapNotNull null
                val recordingId = recording.optString("id").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val title = recording.optString("title").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val credits = recording.optJSONArray("artist-credit")
                val artist = artistCreditName(credits).ifBlank { "Unknown Artist" }
                val firstArtist = credits?.optJSONObject(0)?.optJSONObject("artist")
                val artistId = firstArtist?.optString("id")?.takeIf { it.isNotBlank() }
                val release = chooseRelease(recording.optJSONArray("releases"), expectedAlbum)
                val releaseId = release?.optString("id")?.takeIf { it.isNotBlank() }
                val album = release?.optString("title")?.takeIf { it.isNotBlank() }
                    ?: expectedAlbum.orEmpty()
                val date = recording.optString("first-release-date")
                    .ifBlank { release?.optString("date").orEmpty() }
                val year = date.take(4).toIntOrNull() ?: 0
                val duration = recording.optLong("length", -1L).takeIf { it >= 0L }
                val baseScore = recording.optInt("score", 0)
                val adjustedScore = adjustedScore(
                    baseScore = baseScore,
                    resultTitle = title,
                    resultArtist = artist,
                    resultAlbum = album,
                    resultDurationMs = duration,
                    expectedTitle = expectedTitle,
                    expectedArtist = expectedArtist,
                    expectedAlbum = expectedAlbum,
                    expectedDurationMs = expectedDurationMs
                )
                MusicBrainzMatch(
                    recordingId = recordingId,
                    releaseId = releaseId,
                    artistId = artistId,
                    title = title,
                    artist = artist,
                    album = album,
                    year = year,
                    durationMs = duration,
                    score = adjustedScore,
                    disambiguation = recording.optString("disambiguation")
                        .takeIf { it.isNotBlank() }
                )
            }.sortedByDescending { it.score }
        }

        private fun artistCreditName(credits: JSONArray?): String {
            if (credits == null) return ""
            return buildString {
                for (index in 0 until credits.length()) {
                    val credit = credits.optJSONObject(index) ?: continue
                    val name = credit.optString("name").ifBlank {
                        credit.optJSONObject("artist")?.optString("name").orEmpty()
                    }
                    append(name)
                    append(credit.optString("joinphrase"))
                }
            }
        }

        private fun chooseRelease(releases: JSONArray?, expectedAlbum: String?): JSONObject? {
            if (releases == null || releases.length() == 0) return null
            val candidates = (0 until releases.length()).mapNotNull(releases::optJSONObject)
            val expected = normalize(expectedAlbum.orEmpty())
            return candidates.maxByOrNull { release ->
                var score = 0
                if (normalize(release.optString("title")) == expected && expected.isNotBlank()) score += 10
                if (release.optString("status").equals("Official", ignoreCase = true)) score += 2
                if (release.optString("date").isNotBlank()) score += 1
                score
            }
        }

        private fun adjustedScore(
            baseScore: Int,
            resultTitle: String,
            resultArtist: String,
            resultAlbum: String,
            resultDurationMs: Long?,
            expectedTitle: String,
            expectedArtist: String,
            expectedAlbum: String?,
            expectedDurationMs: Long?
        ): Int {
            var score = baseScore
            if (normalize(resultTitle) == normalize(expectedTitle)) score += 8
            if (normalize(resultArtist) == normalize(expectedArtist)) score += 8
            if (!expectedAlbum.isNullOrBlank() && normalize(resultAlbum) == normalize(expectedAlbum)) score += 6
            if (resultDurationMs != null && expectedDurationMs != null) {
                val delta = kotlin.math.abs(resultDurationMs - expectedDurationMs)
                score += when {
                    delta <= 2_000L -> 8
                    delta <= 5_000L -> 4
                    delta >= 30_000L -> -12
                    else -> 0
                }
            }
            return score.coerceIn(0, 100)
        }

        private fun normalize(value: String): String =
            value.lowercase().filter(Char::isLetterOrDigit)
    }
}
