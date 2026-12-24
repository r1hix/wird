package app.wird.android

import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wird.shared.audio.AudioPlaybackState
import app.wird.shared.quran.Ayah
import app.wird.shared.quran.Bookmark
import app.wird.shared.quran.JuzSummary
import app.wird.shared.quran.QuranIndexTab
import app.wird.shared.quran.QuranReaderState
import app.wird.shared.quran.QuranScript
import app.wird.shared.quran.QuranSettings
import app.wird.shared.quran.QuranSettingsRepository
import app.wird.shared.quran.QuranUiState
import app.wird.shared.quran.QuranViewModel
import app.wird.shared.quran.Surah
import app.wird.shared.quran.TajweedParser
import app.wird.shared.quran.TajweedRule
import app.wird.shared.quran.TajweedSpan

private const val BISMILLAH_UTHMANI = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
private const val BISMILLAH_INDOPAK = "بِسۡمِ اللهِ الرَّحۡمٰنِ الرَّحِيۡمِ"

@Composable
private fun rememberQuranFonts(): Pair<FontFamily, FontFamily> {
    val context = LocalContext.current
    return remember(context) {
        val uthmani = FontFamily(Typeface.createFromAsset(context.assets, "fonts/Uthmani.ttf"))
        val indopak = FontFamily(Typeface.createFromAsset(context.assets, "fonts/IndoPak.ttf"))
        uthmani to indopak
    }
}

private fun tajweedColor(rule: TajweedRule, dark: Boolean, fallback: Color): Color = when (rule) {
    TajweedRule.NONE -> fallback
    TajweedRule.SILENT -> if (dark) Color(0xFF6E6A63) else Color(0xFF8E8A82)
    TajweedRule.GHUNNAH -> if (dark) Color(0xFF52B788) else Color(0xFF1B7A4B)
    TajweedRule.IDGHAM_NO_GHUNNAH -> if (dark) Color(0xFF8B8E94) else Color(0xFF7A7D82)
    TajweedRule.IQLAB -> if (dark) Color(0xFF56B4D3) else Color(0xFF1D6F8A)
    TajweedRule.QALQALAH -> if (dark) Color(0xFF639BF2) else Color(0xFF1E5AA8)
    TajweedRule.MADDAH_NORMAL -> if (dark) Color(0xFFE5A44C) else Color(0xFFB86B11)
    TajweedRule.MADDAH_STRONG -> if (dark) Color(0xFFE86F7A) else Color(0xFFB52B3A)
}

private fun buildTajweedText(spans: List<TajweedSpan>, dark: Boolean, primaryColor: Color): AnnotatedString =
    buildAnnotatedString {
        spans.forEach { span ->
            withStyle(SpanStyle(color = tajweedColor(span.rule, dark, primaryColor))) {
                append(span.text)
            }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranScreen(
    viewModel: QuranViewModel,
    audioController: AudioController,
) {
    val state by viewModel.uiState.collectAsState()
    val audioState by audioController.viewModel.uiState.collectAsState()
    val (uthmaniFont, indopakFont) = rememberQuranFonts()
    val dark = isSystemInDarkTheme()
    var showSearch by remember { mutableStateOf(false) }
    var showDisplay by remember { mutableStateOf(false) }

    val reader = state.reader
    if (reader != null) {
        BackHandler { viewModel.closeReader() }
        QuranReaderView(
            reader = reader,
            settings = state.settings,
            audioState = audioState,
            bookmarkedIds = state.bookmarkedAyahIds,
            uthmaniFont = uthmaniFont,
            indopakFont = indopakFont,
            dark = dark,
            onBack = { viewModel.closeReader() },
            onDisplay = { showDisplay = true },
            onPlaySurah = {
                if (audioState.isActive && audioState.currentSurahId == reader.surah.id) {
                    audioController.togglePlayPause()
                } else {
                    audioController.playSurah(reader.surah, 1)
                }
            },
            onToggleBookmark = viewModel::toggleBookmark,
            onPlayAyah = { ayah ->
                viewModel.markLastRead(reader.surah.id, ayah.ayahNumber)
                if (audioState.isActive &&
                    audioState.currentSurahId == reader.surah.id &&
                    audioState.currentAyahNumber == ayah.ayahNumber
                ) {
                    audioController.togglePlayPause()
                } else {
                    audioController.playSurah(reader.surah, ayah.ayahNumber)
                }
            },
            onAdjacentSurah = viewModel::openAdjacentSurah,
        )
    } else {
        QuranIndexView(
            state = state,
            uthmaniFont = uthmaniFont,
            onSelectTab = viewModel::selectTab,
            onContinue = viewModel::continueReading,
            onOpenSurah = { id, ayah -> viewModel.openSurah(id, ayah) },
            onRemoveBookmark = viewModel::removeBookmark,
            onOpenSearch = { showSearch = true },
        )
    }

    if (showDisplay) {
        ModalBottomSheet(
            onDismissRequest = { showDisplay = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            ReadingSheet(
                settings = state.settings,
                uthmaniFont = uthmaniFont,
                indopakFont = indopakFont,
                dark = dark,
                onScript = viewModel::setScript,
                onTranslation = viewModel::setShowTranslation,
                onTajweed = viewModel::setTajweedEnabled,
                onFontSize = viewModel::setFontSizeSp,
                onDone = { showDisplay = false },
            )
        }
    }

    if (showSearch) {
        ModalBottomSheet(
            onDismissRequest = {
                showSearch = false
                viewModel.clearSearch()
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            SearchSheet(
                state = state,
                uthmaniFont = uthmaniFont,
                onQueryChange = viewModel::updateSearchQuery,
                onOpenResult = { surahId, ayahNumber ->
                    showSearch = false
                    viewModel.clearSearch()
                    viewModel.openSurah(surahId, ayahNumber)
                },
            )
        }
    }
}

@Composable
private fun QuranIndexView(
    state: QuranUiState,
    uthmaniFont: FontFamily,
    onSelectTab: (QuranIndexTab) -> Unit,
    onContinue: () -> Unit,
    onOpenSurah: (Int, Int) -> Unit,
    onRemoveBookmark: (Int) -> Unit,
    onOpenSearch: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Quran",
                    color = scheme.onBackground,
                    fontSize = 28.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Search",
                    color = scheme.onSurface,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(scheme.surfaceContainer)
                        .clickable(onClick = onOpenSearch)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        if (state.errorMessage != null) {
            item {
                Text(
                    text = state.errorMessage ?: "",
                    color = scheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(scheme.surfaceContainer)
                        .padding(20.dp),
                )
            }
        } else if (!state.isReady) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = scheme.primary, strokeWidth = 2.dp)
                }
            }
        } else {
            state.lastReadSurah?.let { surah ->
                item {
                    ContinueCard(
                        surah = surah,
                        ayahNumber = state.settings.lastReadAyahNumber,
                        uthmaniFont = uthmaniFont,
                        onClick = onContinue,
                    )
                }
            }

            item {
                SegmentedTabs(
                    active = state.activeTab,
                    savedCount = state.bookmarks.size,
                    onSelect = onSelectTab,
                )
            }

            when (state.activeTab) {
                QuranIndexTab.SURAHS -> {
                    item {
                        SurfaceListCard {
                            state.surahs.forEachIndexed { idx, surah ->
                                SurahRow(
                                    surah = surah,
                                    uthmaniFont = uthmaniFont,
                                    onClick = { onOpenSurah(surah.id, 1) },
                                )
                                if (idx < state.surahs.lastIndex) SubtleDivider()
                            }
                        }
                    }
                }

                QuranIndexTab.JUZ -> {
                    item {
                        SurfaceListCard {
                            state.juzSummaries.forEachIndexed { idx, juz ->
                                JuzRow(
                                    juz = juz,
                                    uthmaniFont = uthmaniFont,
                                    onClick = { onOpenSurah(juz.startSurahId, juz.startAyahNumber) },
                                )
                                if (idx < state.juzSummaries.lastIndex) SubtleDivider()
                            }
                        }
                    }
                }

                QuranIndexTab.SAVED -> {
                    item {
                        if (state.bookmarks.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(scheme.surfaceContainer)
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("No saved ayahs", color = scheme.onSurface, fontSize = 16.sp, fontFamily = FontFamily.Serif)
                                Text(
                                    "Tap the bookmark icon on any ayah while reading.",
                                    color = scheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            SurfaceListCard {
                                state.bookmarks.forEachIndexed { idx, bm ->
                                    BookmarkRow(
                                        bookmark = bm,
                                        uthmaniFont = uthmaniFont,
                                        onOpen = { onOpenSurah(bm.surahId, bm.ayahNumber) },
                                        onRemove = { onRemoveBookmark(bm.ayahId) },
                                    )
                                    if (idx < state.bookmarks.lastIndex) SubtleDivider()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueCard(surah: Surah, ayahNumber: Int, uthmaniFont: FontFamily, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "CONTINUE READING",
                color = scheme.onSurfaceVariant,
                fontSize = 11.sp,
                letterSpacing = 1.4.sp,
            )
            Text(
                text = surah.nameSimple,
                color = scheme.onSurface,
                fontSize = 24.sp,
                fontFamily = FontFamily.Serif,
            )
            Text(
                text = "Ayah $ayahNumber · Juz ${surah.startJuz}",
                color = scheme.primary,
                fontSize = 13.sp,
            )
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
                text = surah.nameArabic,
                color = scheme.onSurface,
                fontFamily = uthmaniFont,
                fontSize = 24.sp,
                lineHeight = 44.sp,
            )
        }
    }
}

@Composable
private fun SegmentedTabs(active: QuranIndexTab, savedCount: Int, onSelect: (QuranIndexTab) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val items = listOf(
        QuranIndexTab.SURAHS to "Surahs",
        QuranIndexTab.JUZ to "Juz",
        QuranIndexTab.SAVED to if (savedCount > 0) "Saved ($savedCount)" else "Saved",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(scheme.surfaceContainer)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { (tab, label) ->
            val selected = tab == active
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (selected) scheme.primaryContainer else Color.Transparent)
                    .clickable { onSelect(tab) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) scheme.primary else scheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun SurfaceListCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 6.dp),
    ) {
        content()
    }
}

@Composable
private fun SubtleDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 20.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun SurahRow(surah: Surah, uthmaniFont: FontFamily, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(scheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Text(surah.id.toString(), color = scheme.onSurfaceVariant, fontSize = 12.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(surah.nameSimple, color = scheme.onSurface, fontSize = 16.sp)
            Text(
                "${surah.nameTranslation} · ${surah.ayahCount} ayahs",
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
                text = surah.nameArabic,
                color = scheme.onSurface,
                fontFamily = uthmaniFont,
                fontSize = 20.sp,
                lineHeight = 36.sp,
            )
        }
    }
}

@Composable
private fun JuzRow(juz: JuzSummary, uthmaniFont: FontFamily, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(scheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Text(juz.juz.toString(), color = scheme.onSurfaceVariant, fontSize = 12.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Juz ${juz.juz}", color = scheme.onSurface, fontSize = 16.sp)
            Text(
                "${juz.startSurahName} · Ayah ${juz.startAyahNumber}",
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(juz.startSurahArabic, color = scheme.onSurface, fontFamily = uthmaniFont, fontSize = 18.sp, lineHeight = 32.sp)
            }
            Text("Page ${juz.startPage}", color = scheme.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

@Composable
private fun BookmarkRow(bookmark: Bookmark, uthmaniFont: FontFamily, onOpen: () -> Unit, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${bookmark.surahName} · ${bookmark.ayahNumber}",
                color = scheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Text(
                "Remove",
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onRemove)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
                text = bookmark.previewArabic,
                color = scheme.onSurface,
                fontFamily = uthmaniFont,
                fontSize = 18.sp,
                lineHeight = 36.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            text = bookmark.previewTranslation,
            color = scheme.onSurfaceVariant,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuranReaderView(
    reader: QuranReaderState,
    settings: QuranSettings,
    audioState: AudioPlaybackState,
    bookmarkedIds: Set<Int>,
    uthmaniFont: FontFamily,
    indopakFont: FontFamily,
    dark: Boolean,
    onBack: () -> Unit,
    onDisplay: () -> Unit,
    onPlaySurah: () -> Unit,
    onToggleBookmark: (Ayah) -> Unit,
    onPlayAyah: (Ayah) -> Unit,
    onAdjacentSurah: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val surah = reader.surah
    val activeFont = if (settings.script == QuranScript.INDOPAK) indopakFont else uthmaniFont
    val listState = rememberLazyListState()
    val isThisSurahActive = audioState.isActive && audioState.currentSurahId == surah.id

    LaunchedEffect(surah.id, reader.initialAyahNumber, reader.ayahs.size) {
        if (reader.ayahs.isNotEmpty() && reader.initialAyahNumber > 1) {
            val offset = if (surah.bismillahPre) 1 else 0
            val target = (reader.initialAyahNumber - 1 + offset).coerceIn(0, reader.ayahs.lastIndex + offset)
            listState.scrollToItem(target)
        } else if (reader.ayahs.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

    LaunchedEffect(audioState.currentSurahId, audioState.currentAyahNumber, reader.ayahs.size) {
        val activeAyah = audioState.currentAyahNumber ?: return@LaunchedEffect
        if (audioState.isActive && audioState.currentSurahId == surah.id && reader.ayahs.isNotEmpty()) {
            val offset = if (surah.bismillahPre) 1 else 0
            val target = (activeAyah - 1 + offset).coerceIn(0, reader.ayahs.lastIndex + offset)
            listState.animateScrollToItem(target)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(scheme.background)) {
        // Minimal reader top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "‹ Back",
                color = scheme.primary,
                fontSize = 15.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onBack)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = surah.nameSimple,
                    color = scheme.onBackground,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Serif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val place = if (surah.revelationPlace.equals("makkah", ignoreCase = true)) "Meccan" else "Medinan"
                Text(
                    text = "$place · ${surah.ayahCount} ayahs",
                    color = scheme.onSurfaceVariant,
                    fontSize = 11.sp,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (isThisSurahActive) scheme.primary else scheme.surfaceContainer)
                        .clickable(onClick = onPlaySurah),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isThisSurahActive && audioState.isPlaying) {
                        PauseIcon(scheme.onPrimary, iconSize = 12.dp)
                    } else {
                        PlayIcon(if (isThisSurahActive) scheme.onPrimary else scheme.primary, iconSize = 12.dp)
                    }
                }
                Text(
                    text = "Aa",
                    color = if (settings.tajweedEnabled) scheme.primary else scheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (settings.tajweedEnabled) scheme.primaryContainer else scheme.surfaceContainer)
                        .clickable(onClick = onDisplay)
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                )
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = scheme.outlineVariant)

        if (reader.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = scheme.primary, strokeWidth = 2.dp)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 40.dp),
            ) {
                if (surah.bismillahPre) {
                    item(key = "bismillah") {
                        BismillahBanner(
                            text = if (settings.script == QuranScript.INDOPAK) BISMILLAH_INDOPAK else BISMILLAH_UTHMANI,
                            fontFamily = activeFont,
                            fontSizeSp = settings.fontSizeSp,
                            dark = dark,
                        )
                    }
                }

                itemsIndexed(reader.ayahs, key = { _, a -> a.id }) { idx, ayah ->
                    val isBookmarked = ayah.id in bookmarkedIds
                    val isLastRead = settings.lastReadSurahId == surah.id && settings.lastReadAyahNumber == ayah.ayahNumber
                    val isAudioActive = isThisSurahActive && audioState.currentAyahNumber == ayah.ayahNumber
                    AyahRow(
                        ayah = ayah,
                        settings = settings,
                        activeFont = activeFont,
                        isBookmarked = isBookmarked,
                        isLastRead = isLastRead,
                        isAudioActive = isAudioActive,
                        isAudioPlaying = isAudioActive && audioState.isPlaying,
                        dark = dark,
                        onToggleBookmark = { onToggleBookmark(ayah) },
                        onTap = { onPlayAyah(ayah) },
                    )
                    if (idx < reader.ayahs.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            thickness = 0.5.dp,
                            color = scheme.outlineVariant,
                        )
                    }
                }

                item(key = "footer") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (surah.id > 1) {
                            Text(
                                text = "‹ Previous",
                                color = scheme.primary,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(scheme.surfaceContainer)
                                    .clickable { onAdjacentSurah(-1) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        if (surah.id < 114) {
                            Text(
                                text = "Next Surah ›",
                                color = scheme.primary,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(scheme.surfaceContainer)
                                    .clickable { onAdjacentSurah(1) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BismillahBanner(
    text: String,
    fontFamily: FontFamily,
    fontSizeSp: Float,
    dark: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val ornament = if (dark) Color(0xFFC4AB75).copy(alpha = 0.62f) else Color(0xFFA68B56).copy(alpha = 0.72f)
    val ornamentSoft = ornament.copy(alpha = ornament.alpha * 0.35f)
    val textColor = if (dark) Color(0xFFE3CFA3) else Color(0xFF7D632E)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .matchParentSize(),
        ) {
            val w = size.width
            val h = size.height
            val cy = h / 2f
            val sideInset = 34.dp.toPx()
            val frameLeft = sideInset
            val frameRight = w - sideInset
            val frameW = (frameRight - frameLeft).coerceAtLeast(1f)
            val corner = 12.dp.toPx()
            val stroke = Stroke(width = 1.dp.toPx())

            val leftLineEnd = (frameLeft - 14.dp.toPx()).coerceAtLeast(0f)
            if (leftLineEnd > 0f) {
                drawLine(
                    brush = Brush.horizontalGradient(listOf(Color.Transparent, ornament), startX = 0f, endX = leftLineEnd),
                    start = Offset(0f, cy),
                    end = Offset(leftLineEnd, cy),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            val rightLineStart = (frameRight + 14.dp.toPx()).coerceAtMost(w)
            if (w > rightLineStart) {
                drawLine(
                    brush = Brush.horizontalGradient(listOf(ornament, Color.Transparent), startX = rightLineStart, endX = w),
                    start = Offset(rightLineStart, cy),
                    end = Offset(w, cy),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            fun drawFinial(xEdge: Float, dir: Float) {
                val outer = Path().apply {
                    moveTo(xEdge, cy - 18.dp.toPx())
                    cubicTo(
                        xEdge + dir * 7.dp.toPx(), cy - 17.dp.toPx(),
                        xEdge + dir * 9.dp.toPx(), cy - 6.dp.toPx(),
                        xEdge + dir * 15.dp.toPx(), cy,
                    )
                    cubicTo(
                        xEdge + dir * 9.dp.toPx(), cy + 6.dp.toPx(),
                        xEdge + dir * 7.dp.toPx(), cy + 17.dp.toPx(),
                        xEdge, cy + 18.dp.toPx(),
                    )
                }
                val inner = Path().apply {
                    moveTo(xEdge + dir * 1.5.dp.toPx(), cy - 11.dp.toPx())
                    cubicTo(
                        xEdge + dir * 5.dp.toPx(), cy - 10.dp.toPx(),
                        xEdge + dir * 6.dp.toPx(), cy - 4.dp.toPx(),
                        xEdge + dir * 9.5.dp.toPx(), cy,
                    )
                    cubicTo(
                        xEdge + dir * 6.dp.toPx(), cy + 4.dp.toPx(),
                        xEdge + dir * 5.dp.toPx(), cy + 10.dp.toPx(),
                        xEdge + dir * 1.5.dp.toPx(), cy + 11.dp.toPx(),
                    )
                    close()
                }
                drawPath(outer, color = ornamentSoft)
                drawPath(outer, color = ornament, style = stroke)
                drawPath(inner, color = ornament.copy(alpha = ornament.alpha * 0.6f))
            }
            drawFinial(frameLeft, -1f)
            drawFinial(frameRight, 1f)

            drawRoundRect(
                color = ornamentSoft.copy(alpha = 0.08f),
                topLeft = Offset(frameLeft, 0f),
                size = Size(frameW, h),
                cornerRadius = CornerRadius(corner, corner),
            )
            drawRoundRect(
                color = ornament,
                topLeft = Offset(frameLeft, 0f),
                size = Size(frameW, h),
                cornerRadius = CornerRadius(corner, corner),
                style = stroke,
            )
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
                text = text,
                color = textColor,
                fontFamily = fontFamily,
                fontSize = (fontSizeSp * 0.88f).sp,
                lineHeight = (fontSizeSp * 2.0f).sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 46.dp, vertical = 10.dp),
            )
        }
    }
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 20.dp),
        thickness = 0.5.dp,
        color = scheme.outlineVariant,
    )
}

@Composable
private fun AyahRow(
    ayah: Ayah,
    settings: QuranSettings,
    activeFont: FontFamily,
    isBookmarked: Boolean,
    isLastRead: Boolean,
    isAudioActive: Boolean,
    isAudioPlaying: Boolean,
    dark: Boolean,
    onToggleBookmark: () -> Unit,
    onTap: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val useTajweed = settings.tajweedEnabled && settings.script == QuranScript.UTHMANI

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isAudioActive) scheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
            .clickable(onClick = onTap)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${ayah.ayahNumber}",
                color = if (isLastRead || isAudioActive) scheme.primary else scheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = if (isLastRead || isAudioActive) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isLastRead || isAudioActive) scheme.primaryContainer else scheme.surfaceContainer)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            )
            if (ayah.sajdah) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Sajdah",
                    color = scheme.primary,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(scheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            // Play button next to Bookmark icon on the right
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (isAudioActive) scheme.primary else scheme.surfaceContainer)
                    .clickable(onClick = onTap),
                contentAlignment = Alignment.Center,
            ) {
                if (isAudioPlaying) {
                    PauseIcon(scheme.onPrimary, iconSize = 10.dp)
                } else {
                    PlayIcon(
                        color = if (isAudioActive) scheme.onPrimary else scheme.onSurfaceVariant,
                        iconSize = 10.dp,
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (isBookmarked) scheme.primaryContainer else Color.Transparent)
                    .clickable(onClick = onToggleBookmark),
                contentAlignment = Alignment.Center,
            ) {
                BookmarkIcon(
                    filled = isBookmarked,
                    color = if (isBookmarked) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.78f),
                    iconSize = 16.dp,
                )
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            if (useTajweed) {
                Text(
                    text = buildTajweedText(ayah.tajweedSpans, dark, scheme.onBackground),
                    fontFamily = activeFont,
                    fontSize = settings.fontSizeSp.sp,
                    lineHeight = (settings.fontSizeSp * 2.0f).sp,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    text = ayah.textFor(settings.script),
                    color = scheme.onBackground,
                    fontFamily = activeFont,
                    fontSize = settings.fontSizeSp.sp,
                    lineHeight = (settings.fontSizeSp * 2.0f).sp,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (settings.showTranslation) {
            Text(
                text = ayah.translationEn,
                color = scheme.onSurfaceVariant,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ReadingSheet(
    settings: QuranSettings,
    uthmaniFont: FontFamily,
    indopakFont: FontFamily,
    dark: Boolean,
    onScript: (QuranScript) -> Unit,
    onTranslation: (Boolean) -> Unit,
    onTajweed: (Boolean) -> Unit,
    onFontSize: (Float) -> Unit,
    onDone: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val activeFont = if (settings.script == QuranScript.INDOPAK) indopakFont else uthmaniFont
    val useTajweed = settings.tajweedEnabled && settings.script == QuranScript.UTHMANI

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Reading", color = scheme.onSurface, fontSize = 20.sp, fontFamily = FontFamily.Serif)
            Text(
                text = "Done",
                color = scheme.primary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(CircleShape)
                    .background(scheme.primaryContainer)
                    .clickable(onClick = onDone)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }

        // Live preview (updates with script, font size, AND Tajweed colors)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.background)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                if (useTajweed) {
                    Text(
                        text = buildTajweedText(TajweedParser.bismillahSpans, dark, scheme.onBackground),
                        fontFamily = activeFont,
                        fontSize = (settings.fontSizeSp * 0.9f).sp,
                        lineHeight = (settings.fontSizeSp * 2.0f).sp,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text(
                        text = if (settings.script == QuranScript.INDOPAK) BISMILLAH_INDOPAK else BISMILLAH_UTHMANI,
                        color = scheme.onBackground,
                        fontFamily = activeFont,
                        fontSize = (settings.fontSizeSp * 0.9f).sp,
                        lineHeight = (settings.fontSizeSp * 2.0f).sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // Script selector
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Script", color = scheme.onSurfaceVariant, fontSize = 12.sp, letterSpacing = 0.8.sp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(scheme.background)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(QuranScript.UTHMANI to "Uthmani", QuranScript.INDOPAK to "IndoPak").forEach { (script, label) ->
                    val selected = settings.script == script
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) scheme.primaryContainer else Color.Transparent)
                            .clickable { onScript(script) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        // Translation toggle (above Tajweed)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("English translation", color = scheme.onSurface, fontSize = 16.sp)
                Text("Saheeh International", color = scheme.onSurfaceVariant, fontSize = 12.sp)
            }
            Switch(
                checked = settings.showTranslation,
                onCheckedChange = onTranslation,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = scheme.primary,
                    checkedThumbColor = scheme.onPrimary,
                ),
            )
        }

        // Tajweed toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Tajweed colors", color = scheme.onSurface, fontSize = 16.sp)
                Text(
                    text = if (settings.script == QuranScript.INDOPAK) {
                        "Switches to Uthmani script"
                    } else {
                        "Color-coded pronunciation rules"
                    },
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
            Switch(
                checked = settings.tajweedEnabled,
                onCheckedChange = onTajweed,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = scheme.primary,
                    checkedThumbColor = scheme.onPrimary,
                ),
            )
        }

        if (settings.tajweedEnabled) {
            TajweedLegend(dark = dark)
        }

        // Font size slider
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Arabic size", color = scheme.onSurfaceVariant, fontSize = 12.sp, letterSpacing = 0.8.sp)
                Text("${settings.fontSizeSp.toInt()} pt", color = scheme.onSurface, fontSize = 12.sp)
            }
            Slider(
                value = settings.fontSizeSp,
                onValueChange = onFontSize,
                valueRange = QuranSettingsRepository.MIN_FONT_SIZE..QuranSettingsRepository.MAX_FONT_SIZE,
                colors = SliderDefaults.colors(
                    thumbColor = scheme.primary,
                    activeTrackColor = scheme.primary,
                    inactiveTrackColor = scheme.outlineVariant,
                ),
            )
        }
    }
}

@Composable
private fun TajweedLegend(dark: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val entries = listOf(
        TajweedRule.GHUNNAH to "Ghunnah / Ikhfa",
        TajweedRule.IQLAB to "Iqlab",
        TajweedRule.QALQALAH to "Qalqalah",
        TajweedRule.MADDAH_NORMAL to "Madd (2–4)",
        TajweedRule.MADDAH_STRONG to "Madd (long)",
        TajweedRule.SILENT to "Silent / Wasl",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.background)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        entries.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { (rule, label) ->
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(tajweedColor(rule, dark, scheme.onBackground)),
                        )
                        Text(label, color = scheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSheet(
    state: QuranUiState,
    uthmaniFont: FontFamily,
    onQueryChange: (String) -> Unit,
    onOpenResult: (Int, Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Search Quran", color = scheme.onSurface, fontSize = 20.sp, fontFamily = FontFamily.Serif)
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onQueryChange,
            placeholder = { Text("Search translation or Arabic…", color = scheme.onSurfaceVariant) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = scheme.primary,
                unfocusedBorderColor = scheme.outlineVariant,
                focusedContainerColor = scheme.background,
                unfocusedContainerColor = scheme.background,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        if (state.isSearching) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = scheme.primary, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            }
        } else if (state.searchQuery.trim().length >= 2 && state.searchResults.isEmpty()) {
            Text(
                "No matches found.",
                color = scheme.onSurfaceVariant,
                fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(340.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(state.searchResults, key = { _, r -> r.ayahId }) { idx, result ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenResult(result.surahId, result.ayahNumber) }
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "${result.surahName} · ${result.ayahNumber}",
                            color = scheme.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                result.textUthmani,
                                color = scheme.onSurface,
                                fontFamily = uthmaniFont,
                                fontSize = 17.sp,
                                lineHeight = 34.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Text(
                            result.translationEn,
                            color = scheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (idx < state.searchResults.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = scheme.outlineVariant)
                    }
                }
            }
        }
    }
}
