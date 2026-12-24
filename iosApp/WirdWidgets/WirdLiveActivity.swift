import ActivityKit
import AppIntents
import SwiftUI
import WidgetKit

struct WirdLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: WirdAudioActivityAttributes.self) { context in
            LockScreenMediaPlayerView(state: context.state)
                .activityBackgroundTint(WirdTheme.mediaBackground)
                .activitySystemActionForegroundColor(WirdTheme.mediaAccent)
                .widgetURL(WirdAppGroup.quranURL(surahId: context.state.surahId, ayahNumber: context.state.ayahNumber))
        } dynamicIsland: { context in
            let state = context.state
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    SurahArtworkBadge(surahId: state.surahId, size: 36)
                        .padding(.leading, 4)
                }

                DynamicIslandExpandedRegion(.center) {
                    VStack(spacing: 1) {
                        Text(state.surahName)
                            .font(.system(size: 14, weight: .semibold, design: .serif))
                            .foregroundStyle(WirdTheme.mediaPrimary)
                            .lineLimit(1)
                        Text("Ayah \(state.ayahNumber) · \(state.reciterName)")
                            .font(.system(size: 11))
                            .foregroundStyle(WirdTheme.mediaSecondary)
                            .lineLimit(1)
                    }
                }

                DynamicIslandExpandedRegion(.trailing) {
                    PlaybackStatusGlyph(isPlaying: state.isPlaying, isBuffering: state.isBuffering)
                        .padding(.trailing, 4)
                }

                DynamicIslandExpandedRegion(.bottom) {
                    VStack(spacing: 10) {
                        // Holding the Dynamic Island pops open the Arabic text of the current Ayah.
                        if !state.arabicText.isEmpty {
                            Text(state.arabicText)
                                .font(WirdTheme.quranFont(scriptRaw: state.scriptRaw, size: 19))
                                .lineSpacing(state.scriptRaw == "indopak" ? 16 : 10)
                                .foregroundStyle(WirdTheme.mediaPrimary)
                                .multilineTextAlignment(.center)
                                .lineLimit(3)
                                .minimumScaleFactor(0.68)
                                .frame(maxWidth: .infinity)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 6)
                                .environment(\.layoutDirection, .rightToLeft)
                        }

                        MediaProgressBar(
                            progress: state.progress,
                            leadingLabel: "Ayah \(state.ayahNumber)",
                            trailingLabel: "\(state.totalAyahs)"
                        )

                        MediaTransportControls(isPlaying: state.isPlaying, compact: true)
                    }
                    .padding(.horizontal, 4)
                    .padding(.top, 2)
                }
            } compactLeading: {
                ZStack {
                    RoundedRectangle(cornerRadius: 6)
                        .fill(
                            LinearGradient(
                                colors: [WirdTheme.mediaAccentDeep, WirdTheme.mediaAccent.opacity(0.85)],
                                startPoint: .topLeading,
                                endPoint: .bottomTrailing
                            )
                        )
                        .frame(width: 22, height: 22)
                    Text("\(state.surahId)")
                        .font(.system(size: 10, weight: .bold, design: .rounded))
                        .foregroundStyle(WirdTheme.mediaPrimary)
                        .minimumScaleFactor(0.65)
                }
            } compactTrailing: {
                PlaybackStatusGlyph(isPlaying: state.isPlaying, isBuffering: state.isBuffering, size: 13)
            } minimal: {
                PlaybackStatusGlyph(isPlaying: state.isPlaying, isBuffering: state.isBuffering, size: 13)
            }
            .widgetURL(WirdAppGroup.quranURL(surahId: state.surahId, ayahNumber: state.ayahNumber))
            .keylineTint(WirdTheme.mediaAccent)
        }
    }
}

// MARK: - Lock Screen Spotify-style Media Player

private struct LockScreenMediaPlayerView: View {
    let state: WirdAudioActivityAttributes.ContentState

    var body: some View {
        VStack(spacing: 12) {
            HStack(spacing: 12) {
                SurahArtworkBadge(surahId: state.surahId, size: 46)

                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(state.surahName)
                            .font(.system(size: 16, weight: .semibold, design: .serif))
                            .foregroundStyle(WirdTheme.mediaPrimary)
                            .lineLimit(1)
                        Text(state.surahNameArabic)
                            .font(WirdTheme.quranFont(scriptRaw: "uthmani", size: 15))
                            .foregroundStyle(WirdTheme.mediaSecondary)
                            .lineLimit(1)
                            .environment(\.layoutDirection, .rightToLeft)
                    }
                    Text("Ayah \(state.ayahNumber) · \(state.reciterName)")
                        .font(.system(size: 12.5))
                        .foregroundStyle(WirdTheme.mediaSecondary)
                        .lineLimit(1)
                }

                Spacer(minLength: 8)

                PlaybackStatusGlyph(isPlaying: state.isPlaying, isBuffering: state.isBuffering, size: 18)
            }

            MediaProgressBar(
                progress: state.progress,
                leadingLabel: "Ayah \(state.ayahNumber)",
                trailingLabel: "of \(state.totalAyahs)"
            )

            MediaTransportControls(isPlaying: state.isPlaying, compact: false)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 14)
        .background(
            LinearGradient(
                colors: [
                    WirdTheme.mediaAccentDeep.opacity(0.32),
                    WirdTheme.mediaBackground,
                ],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
        )
    }
}

// MARK: - Shared Media Subviews

private struct SurahArtworkBadge: View {
    let surahId: Int
    let size: CGFloat

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.24, style: .continuous)
                .fill(
                    LinearGradient(
                        colors: [WirdTheme.mediaAccentDeep, WirdTheme.mediaAccent.opacity(0.85)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
                .frame(width: size, height: size)
            VStack(spacing: -1) {
                Image(systemName: "book.closed.fill")
                    .font(.system(size: size * 0.24, weight: .medium))
                Text("\(surahId)")
                    .font(.system(size: size * 0.28, weight: .bold, design: .rounded))
                    .monospacedDigit()
            }
            .foregroundStyle(WirdTheme.mediaPrimary)
        }
    }
}

private struct PlaybackStatusGlyph: View {
    let isPlaying: Bool
    let isBuffering: Bool
    var size: CGFloat = 15

    var body: some View {
        if isBuffering {
            Image(systemName: "ellipsis")
                .font(.system(size: size, weight: .semibold))
                .foregroundStyle(WirdTheme.mediaAccent)
        } else if isPlaying {
            Image(systemName: "waveform")
                .font(.system(size: size, weight: .semibold))
                .foregroundStyle(WirdTheme.mediaAccent)
        } else {
            Image(systemName: "pause.fill")
                .font(.system(size: size * 0.85, weight: .semibold))
                .foregroundStyle(WirdTheme.mediaSecondary)
        }
    }
}

private struct MediaProgressBar: View {
    let progress: Double
    let leadingLabel: String
    let trailingLabel: String

    var body: some View {
        VStack(spacing: 4) {
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule()
                        .fill(WirdTheme.mediaPrimary.opacity(0.18))
                        .frame(height: 4)
                    Capsule()
                        .fill(WirdTheme.mediaAccent)
                        .frame(width: max(4, geo.size.width * progress), height: 4)
                }
            }
            .frame(height: 4)

            HStack {
                Text(leadingLabel)
                Spacer()
                Text(trailingLabel)
            }
            .font(.system(size: 10.5, design: .rounded))
            .monospacedDigit()
            .foregroundStyle(WirdTheme.mediaSecondary)
        }
    }
}

private struct MediaTransportControls: View {
    let isPlaying: Bool
    let compact: Bool

    var body: some View {
        HStack(spacing: compact ? 26 : 36) {
            Button(intent: PreviousAyahLiveIntent()) {
                Image(systemName: "backward.end.fill")
                    .font(.system(size: compact ? 15 : 18, weight: .medium))
                    .foregroundStyle(WirdTheme.mediaPrimary)
                    .frame(width: compact ? 30 : 36, height: compact ? 28 : 34)
            }
            .buttonStyle(.plain)

            Button(intent: ToggleAudioLiveIntent()) {
                ZStack {
                    Circle()
                        .fill(WirdTheme.mediaPrimary)
                        .frame(width: compact ? 34 : 40, height: compact ? 34 : 40)
                    Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                        .font(.system(size: compact ? 14 : 16, weight: .semibold))
                        .foregroundStyle(WirdTheme.mediaBackground)
                }
            }
            .buttonStyle(.plain)

            Button(intent: NextAyahLiveIntent()) {
                Image(systemName: "forward.end.fill")
                    .font(.system(size: compact ? 15 : 18, weight: .medium))
                    .foregroundStyle(WirdTheme.mediaPrimary)
                    .frame(width: compact ? 30 : 36, height: compact ? 28 : 34)
            }
            .buttonStyle(.plain)
        }
        .frame(maxWidth: .infinity, alignment: .center)
    }
}
