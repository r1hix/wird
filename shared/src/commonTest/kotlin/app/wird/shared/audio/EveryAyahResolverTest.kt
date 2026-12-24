package app.wird.shared.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EveryAyahResolverTest {

    @Test
    fun formatsFileNameAndUrlsWithZeroPadding() {
        assertEquals("001001.mp3", EveryAyahResolver.formatFileName(1, 1))
        assertEquals("114006.mp3", EveryAyahResolver.formatFileName(114, 6))
        assertEquals("002286.mp3", EveryAyahResolver.formatFileName(2, 286))
        assertEquals(
            "https://everyayah.com/data/Alafasy_128kbps/001007.mp3",
            EveryAyahResolver.remoteUrl(Reciter.ALAFASY, 1, 7),
        )
        assertEquals(
            "Minshawy_Murattal_128kbps/036001.mp3",
            EveryAyahResolver.relativeCachePath(Reciter.MINSHAWI, 36, 1),
        )
    }

    @Test
    fun rejectsOutOfRangeSurahOrAyah() {
        assertFailsWith<IllegalArgumentException> { EveryAyahResolver.formatFileName(0, 1) }
        assertFailsWith<IllegalArgumentException> { EveryAyahResolver.formatFileName(115, 1) }
        assertFailsWith<IllegalArgumentException> { EveryAyahResolver.formatFileName(1, 0) }
    }

    @Test
    fun buildsSurahTracksUsingLocalPathWhenCached() {
        val tracks = EveryAyahResolver.buildSurahTracks(
            reciter = Reciter.HUSARY,
            surahId = 1,
            surahName = "Al-Fatihah",
            ayahCount = 3,
            localPathLookup = { _, ayah -> if (ayah == 2) "/cache/001002.mp3" else null },
        )
        assertEquals(3, tracks.size)
        assertFalse(tracks[0].isCached)
        assertNull(tracks[0].localPath)
        assertTrue(tracks[1].isCached)
        assertEquals("/cache/001002.mp3", tracks[1].localPath)
        assertFalse(tracks[2].isCached)
    }
}
