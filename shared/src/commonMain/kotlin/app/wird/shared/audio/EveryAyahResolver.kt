package app.wird.shared.audio

/**
 * Stateless mapper from `(reciter, surahId, ayahNumber)` to EveryAyah CDN URLs
 * and relative local cache paths.
 */
object EveryAyahResolver {
    const val BASE_URL = "https://everyayah.com/data"

    fun formatFileName(surahId: Int, ayahNumber: Int): String {
        require(surahId in 1..114) { "surahId must be in 1..114, was $surahId" }
        require(ayahNumber >= 1) { "ayahNumber must be >= 1, was $ayahNumber" }
        return "${surahId.pad3()}${ayahNumber.pad3()}.mp3"
    }

    fun remoteUrl(reciter: Reciter, surahId: Int, ayahNumber: Int): String =
        "$BASE_URL/${reciter.everyAyahFolder}/${formatFileName(surahId, ayahNumber)}"

    fun relativeCachePath(reciter: Reciter, surahId: Int, ayahNumber: Int): String =
        "${reciter.everyAyahFolder}/${formatFileName(surahId, ayahNumber)}"

    fun buildSurahTracks(
        reciter: Reciter,
        surahId: Int,
        surahName: String,
        ayahCount: Int,
        localPathLookup: (surahId: Int, ayahNumber: Int) -> String? = { _, _ -> null },
    ): List<AyahAudioTrack> {
        require(surahId in 1..114) { "surahId must be in 1..114, was $surahId" }
        require(ayahCount >= 1) { "ayahCount must be >= 1, was $ayahCount" }
        return (1..ayahCount).map { ayahNumber ->
            AyahAudioTrack(
                surahId = surahId,
                ayahNumber = ayahNumber,
                surahName = surahName,
                reciter = reciter,
                remoteUrl = remoteUrl(reciter, surahId, ayahNumber),
                localPath = localPathLookup(surahId, ayahNumber),
            )
        }
    }

    private fun Int.pad3(): String = toString().padStart(3, '0')
}
