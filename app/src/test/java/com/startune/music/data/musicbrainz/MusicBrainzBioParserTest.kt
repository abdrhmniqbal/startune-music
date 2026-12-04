package com.startune.music.data.musicbrainz

import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Test

class MusicBrainzBioParserTest {

    @Test
    fun parseWikiLinksFromArtistRelations_extractsWikipediaAndWikidata() {
        val json = JSONObject(
            """
            {
              "relations": [
                { "type": "wikidata", "url": { "resource": "https://www.wikidata.org/wiki/Q113189277" } },
                { "type": "wikipedia", "url": { "resource": "https://en.wikipedia.org/wiki/NewJeans" } }
              ]
            }
            """.trimIndent()
        )

        val (wikiTitle, qid) = MusicBrainzApiService.parseWikiLinksFromArtistRelations(json)

        assertThat(wikiTitle).isEqualTo("NewJeans")
        assertThat(qid).isEqualTo("Q113189277")
    }

    @Test
    fun parseWikipediaBioResponse_extractsBioAndThumbnailForMusicArtist() {
        val json = JSONObject(
            """
            {
              "query": {
                "pages": {
                  "71357738": {
                    "title": "NewJeans",
                    "extract": "NewJeans is a South Korean girl group formed by ADOR.\n\nThey debuted in 2022.",
                    "thumbnail": { "source": "https://example.com/newjeans.jpg" },
                    "pageprops": { "wikibase-shortdesc": "South Korean girl group" }
                  }
                }
              }
            }
            """.trimIndent()
        )

        val result = MusicBrainzApiService.parseWikipediaBioResponse(json, requireMusicContext = true)

        assertThat(result).isNotNull()
        assertThat(result!!.bio).contains("South Korean girl group")
        assertThat(result.bio).contains("\n\n")
        assertThat(result.imageUrl).isEqualTo("https://example.com/newjeans.jpg")
    }

    @Test
    fun parseWikipediaBioResponse_rejectsDisambiguationAndNonMusicPagesWhenRequired() {
        val disambig = JSONObject(
            """
            {
              "query": {
                "pages": {
                  "123": {
                    "extract": "Bibi may refer to several topics.",
                    "pageprops": { "disambiguation": "" }
                  }
                }
              }
            }
            """.trimIndent()
        )
        val nonMusic = JSONObject(
            """
            {
              "query": {
                "pages": {
                  "456": {
                    "extract": "An apple is a round edible fruit produced by an apple tree.",
                    "pageprops": { "wikibase-shortdesc": "Edible fruit" }
                  }
                }
              }
            }
            """.trimIndent()
        )

        assertThat(MusicBrainzApiService.parseWikipediaBioResponse(disambig, requireMusicContext = false)).isNull()
        assertThat(MusicBrainzApiService.parseWikipediaBioResponse(nonMusic, requireMusicContext = true)).isNull()
    }

    @Test
    fun trimBioForDisplay_capsLongIntrosAtSentenceBoundary() {
        val longBio = (1..10).joinToString(" ") {
            "This is sentence number $it about the artist's discography and chart history."
        }
        val trimmed = MusicBrainzApiService.trimBioForDisplay(longBio)
        assertThat(trimmed.length).isAtMost(550)
        assertThat(trimmed).endsWith(".")
    }
}
