package com.movir.tv

import com.movir.tv.data.TmdbClient
import com.movir.tv.player.AdShield
import com.movir.tv.player.StreamServers
import com.movir.tv.player.SubtitleRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MovirCoreTest {
    @Test
    fun streamServers_vidyIsFirstPriority() {
        assertEquals("vidy", StreamServers.ALL.first().id)
        val url = StreamServers.getById("vidy").buildUrl(550, "movie", resumeSec = 120)
        assertEquals("https://www.vidy.st/movie/550?progress=120", url)
    }

    @Test
    fun adShield_blocksAdHostsAndAllowsVideoStream() {
        assertTrue(AdShield.isBlockedRequest("https://popads.net/pop.js"))
        assertTrue(AdShield.isBlockedRequest("https://directyp.org/4/4d2102985"))
        assertFalse(AdShield.isBlockedRequest("https://www.vidy.st/movie/550"))
        assertTrue(AdShield.isMediaStreamUrl("https://cdn.example.com/master.m3u8?token=abc"))
        assertTrue(AdShield.isMediaStreamUrl("https://cdn-iad.example.com/upload/shadow/master.m3u8?head=1"))
        assertFalse(AdShield.isMediaStreamUrl("https://cdn.example.com/ads/preroll.m3u8"))
        assertFalse(AdShield.isMediaStreamUrl("https://popads.net/ad.m3u8"))
    }

    @Test
    fun adShield_detectsSubtitleUrlsAndMimeTypes() {
        assertTrue(AdShield.isSubtitleUrl("https://cdn.example.com/subs/movie_ms.vtt?v=1"))
        assertTrue(AdShield.isSubtitleUrl("https://cdn.example.com/subs/movie_en.srt"))
        assertFalse(AdShield.isSubtitleUrl("https://popads.net/fake.vtt"))
        assertEquals("text/vtt", AdShield.inferSubtitleMimeType("https://cdn.example.com/a.vtt"))
        assertEquals("application/x-subrip", AdShield.inferSubtitleMimeType("https://cdn.example.com/a.srt?x=1"))
    }

    @Test
    fun subtitleRepository_parsesAndPrioritizesMalayAndEnglish() {
        val sampleJson = """
            [
              {"url":"https://sub.wyzie.ru/fr.srt","language":"fr","display":"French","format":"srt"},
              {"url":"https://sub.wyzie.ru/en.vtt","language":"eng","display":"English","format":"vtt"},
              {"url":"https://sub.wyzie.ru/ms.srt","language":"may","display":"Malay","format":"srt"}
            ]
        """.trimIndent()
        val parsed = SubtitleRepository.parseWyzieJson(sampleJson)
        assertEquals(3, parsed.size)
        assertEquals("ms", parsed[0].language)
        assertEquals("application/x-subrip", parsed[0].mimeType)
        assertEquals("en", parsed[1].language)
        assertEquals("text/vtt", parsed[1].mimeType)
        assertEquals("fr", parsed[2].language)
    }

    @Test
    fun tmdbClient_fetchesTrending() = runBlocking {
        val row = TmdbClient.fetchCategory(TmdbClient.homeCategories.first())
        assertTrue("Expected trending items from TMDB", row.items.isNotEmpty())
    }
}
