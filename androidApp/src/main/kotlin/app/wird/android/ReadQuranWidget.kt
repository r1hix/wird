package app.wird.android

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle

class ReadQuranWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ReadQuranWidget()
}

class ReadQuranWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL_SIZE, WIDE_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WirdWidgetStore.loadQuranSnapshot(context)
        val openQuranIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(WidgetDeepLink.EXTRA_TAB, WidgetDeepLink.TAB_QURAN)
            putExtra(WidgetDeepLink.EXTRA_SURAH_ID, data.surahId)
            putExtra(WidgetDeepLink.EXTRA_AYAH_NUMBER, data.ayahNumber)
        }

        provideContent {
            val isWide = LocalSize.current.width >= WIDE_SIZE.width
            ReadQuranContent(
                data = data,
                isWide = isWide,
                openIntent = openQuranIntent,
            )
        }
    }

    companion object {
        private val SMALL_SIZE = DpSize(140.dp, 110.dp)
        private val WIDE_SIZE = DpSize(250.dp, 110.dp)
    }
}

@Composable
private fun ReadQuranContent(
    data: WidgetQuranData,
    isWide: Boolean,
    openIntent: Intent,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetColors.background)
            .cornerRadius(22.dp)
            .padding(14.dp)
            .clickable(actionStartActivity(openIntent)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isWide) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "CONTINUE READING",
                        style = TextStyle(
                            color = WidgetColors.secondaryText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(2.dp))
                    Text(
                        text = data.surahName,
                        style = TextStyle(
                            color = WidgetColors.primaryText,
                            fontSize = 22.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = "Ayah ${data.ayahNumber} of ${data.ayahCount} · Juz ${data.juz}",
                        style = TextStyle(
                            color = WidgetColors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
                Spacer(GlanceModifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = data.surahNameArabic,
                        style = TextStyle(
                            color = WidgetColors.primaryText,
                            fontSize = 20.sp,
                        ),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    Text(
                        text = "Resume ›",
                        style = TextStyle(
                            color = WidgetColors.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        modifier = GlanceModifier
                            .background(WidgetColors.accentSoft)
                            .cornerRadius(99.dp)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
            if (data.previewTranslation.isNotBlank()) {
                Spacer(GlanceModifier.height(6.dp))
                Text(
                    text = data.previewTranslation,
                    style = TextStyle(color = WidgetColors.secondaryText, fontSize = 11.sp),
                    maxLines = 2,
                )
            }
        } else {
            Text(
                text = "READ QURAN",
                style = TextStyle(
                    color = WidgetColors.secondaryText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = data.surahNameArabic,
                style = TextStyle(
                    color = WidgetColors.primaryText,
                    fontSize = 18.sp,
                ),
                maxLines = 1,
            )
            Text(
                text = data.surahName,
                style = TextStyle(
                    color = WidgetColors.primaryText,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Text(
                text = "Ayah ${data.ayahNumber} · Juz ${data.juz}",
                style = TextStyle(
                    color = WidgetColors.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }

        Spacer(GlanceModifier.height(8.dp))

        LinearProgressIndicator(
            progress = data.progress,
            color = WidgetColors.accent,
            backgroundColor = WidgetColors.card,
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(5.dp)
                .cornerRadius(99.dp),
        )
    }
}
