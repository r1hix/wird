package app.wird.shared.audio

/**
 * Curated high-quality Murattal reciters hosted on EveryAyah.
 * Default is [ALAFASY].
 */
enum class Reciter(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val everyAyahFolder: String,
) {
    ALAFASY(
        id = "alafasy",
        displayName = "Mishary Alafasy",
        subtitle = "Murattal · 128 kbps",
        everyAyahFolder = "Alafasy_128kbps",
    ),
    HUSARY(
        id = "husary",
        displayName = "Mahmoud Al-Husary",
        subtitle = "Murattal · 128 kbps",
        everyAyahFolder = "Husary_128kbps",
    ),
    MINSHAWI(
        id = "minshawi",
        displayName = "Muhammad Al-Minshawi",
        subtitle = "Murattal · 128 kbps",
        everyAyahFolder = "Minshawy_Murattal_128kbps",
    ),
    SUDAIS(
        id = "sudais",
        displayName = "Abdur-Rahman As-Sudais",
        subtitle = "Murattal · 192 kbps",
        everyAyahFolder = "Abdurrahmaan_As-Sudais_192kbps",
    ),
}

/** A single ayah track resolved for native audio playback. */
data class AyahAudioTrack(
    val surahId: Int,
    val ayahNumber: Int,
    val surahName: String,
    val reciter: Reciter,
    val remoteUrl: String,
    /** Absolute local filesystem path if already cached on device; `null` otherwise. */
    val localPath: String?,
) {
    val isCached: Boolean get() = localPath != null
}

/** Playback speed options exposed in the player settings sheet. */
enum class PlaybackSpeed(val multiplier: Float, val label: String) {
    NORMAL(1.0f, "1×"),
    FAST(1.5f, "1.5×"),
    DOUBLE(2.0f, "2×"),
}

/** Repeat behavior for ayah audio playback. */
enum class LoopMode(val label: String) {
    OFF("Off"),
    SURAH("Surah"),
    AYAH("Ayah");

    fun next(): LoopMode = when (this) {
        OFF -> SURAH
        SURAH -> AYAH
        AYAH -> OFF
    }
}

/** Immutable playback + cache state rendered by both native UIs. */
data class AudioPlaybackState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val reciter: Reciter = Reciter.ALAFASY,
    val playbackSpeed: PlaybackSpeed = PlaybackSpeed.NORMAL,
    val loopMode: LoopMode = LoopMode.OFF,
    val currentSurahId: Int? = null,
    val currentSurahName: String? = null,
    val currentAyahNumber: Int? = null,
    val totalAyahs: Int = 0,
    val cachedAyahCount: Int = 0,
    val cacheSizeBytes: Long = 0L,
    val errorMessage: String? = null,
) {
    val isSurahFullyCached: Boolean
        get() = totalAyahs > 0 && cachedAyahCount >= totalAyahs
}
