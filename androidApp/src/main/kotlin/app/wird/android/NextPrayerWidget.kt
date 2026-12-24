package app.wird.android

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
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
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.wird.shared.prayer.PrayerCalculator
import app.wird.shared.prayer.PrayerName
import app.wird.shared.prayer.UpcomingPrayerEvent
import java.util.Date
import java.util.TimeZone

class NextPrayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextPrayerWidget()
}

class NextPrayerWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL_SIZE, WIDE_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = WirdWidgetStore.loadPrayerSettings(context)
        val now = System.currentTimeMillis()
        val event = PrayerCalculator.nextScheduleEvent(
            latitude = settings.latitude,
            longitude = settings.longitude,
            method = settings.method,
            madhab = settings.madhab,
            nowEpochMillis = now,
            timeZoneId = TimeZone.getDefault().id,
        )
        WirdWidgetStore.scheduleNextPrayerRefresh(context, event.epochMillis)

        val timeFormat = DateFormat.getTimeFormat(context)
        val openPrayerIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(WidgetDeepLink.EXTRA_TAB, WidgetDeepLink.TAB_PRAYER)
        }

        provideContent {
            val isWide = LocalSize.current.width >= WIDE_SIZE.width
            NextPrayerContent(
                cityName = settings.cityName,
                event = event,
                formatTime = { millis -> timeFormat.format(Date(millis)) },
                isWide = isWide,
                openIntent = openPrayerIntent,
            )
        }
    }

    companion object {
        private val SMALL_SIZE = DpSize(140.dp, 110.dp)
        private val WIDE_SIZE = DpSize(250.dp, 110.dp)
    }
}

@Composable
private fun NextPrayerContent(
    cityName: String,
    event: UpcomingPrayerEvent,
    formatTime: (Long) -> String,
    isWide: Boolean,
    openIntent: Intent,
) {
    val modifier = GlanceModifier
        .fillMaxSize()
        .background(WidgetColors.background)
        .cornerRadius(22.dp)
        .padding(14.dp)
        .clickable(actionStartActivity(openIntent))

    if (isWide) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (event.isTomorrow) "TOMORROW" else "NEXT",
                    style = TextStyle(
                        color = WidgetColors.secondaryText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    text = event.name.widgetTitle(),
                    style = TextStyle(
                        color = WidgetColors.primaryText,
                        fontSize = 24.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = formatTime(event.epochMillis),
                    style = TextStyle(
                        color = WidgetColors.accent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(6.dp))
                Text(
                    text = cityName,
                    style = TextStyle(color = WidgetColors.secondaryText, fontSize = 11.sp),
                    maxLines = 1,
                )
            }

            Spacer(GlanceModifier.width(10.dp))

            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .background(WidgetColors.card)
                    .cornerRadius(14.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                event.schedule.times.forEach { item ->
                    val isNext = item.name == event.name
                    val isSunrise = item.name == PrayerName.SUNRISE
                    val rowColor = when {
                        isNext -> WidgetColors.accent
                        isSunrise -> WidgetColors.secondaryText
                        else -> WidgetColors.primaryText
                    }
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(6.dp)
                            .then(if (isNext) GlanceModifier.background(WidgetColors.accentSoft) else GlanceModifier)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.name.widgetTitle(),
                            style = TextStyle(
                                color = rowColor,
                                fontSize = 11.sp,
                                fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                            ),
                            modifier = GlanceModifier.defaultWeight(),
                            maxLines = 1,
                        )
                        Text(
                            text = formatTime(item.epochMillis),
                            style = TextStyle(
                                color = rowColor,
                                fontSize = 11.sp,
                                fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    } else {
        Column(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (event.isTomorrow) "TOMORROW" else "NEXT",
                style = TextStyle(
                    color = WidgetColors.secondaryText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = event.name.widgetTitle(),
                style = TextStyle(
                    color = WidgetColors.primaryText,
                    fontSize = 24.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Text(
                text = formatTime(event.epochMillis),
                style = TextStyle(
                    color = WidgetColors.accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(8.dp))
            Text(
                text = cityName,
                style = TextStyle(color = WidgetColors.secondaryText, fontSize = 11.sp),
                maxLines = 1,
            )
        }
    }
}
