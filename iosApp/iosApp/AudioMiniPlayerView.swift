import Shared
import SwiftUI

func formatCacheBytes(_ bytes: Int64) -> String {
    if bytes <= 0 { return "0 KB" }
    if bytes < 1024 * 1024 {
        return "\(max(1, bytes / 1024)) KB"
    }
    if bytes < 1024 * 1024 * 1024 {
        return String(format: "%.1f MB", Double(bytes) / (1024.0 * 1024.0))
    }
    return String(format: "%.2f GB", Double(bytes) / (1024.0 * 1024.0 * 1024.0))
}

struct AudioMiniPlayerBar: View {
    let state: AudioPlaybackState
    let onOpenAudioSettings: () -> Void
    let onCycleLoop: () -> Void
    let onTogglePlayPause: () -> Void
    let onPrevious: () -> Void
    let onNext: () -> Void
    let onClose: () -> Void

    var body: some View {
        HStack(spacing: 4) {
            VStack(alignment: .leading, spacing: 2) {
                Text("\(state.currentSurahName ?? "Surah") · \(state.currentAyahNumber?.intValue ?? 1)/\(state.totalAyahs)")
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(Color("PrimaryText"))
                    .lineLimit(1)

                Text(state.errorMessage ?? state.reciter.displayName)
                    .font(.system(size: 12))
                    .foregroundStyle(state.errorMessage != nil ? Color.red : Color("SecondaryText"))
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .onTapGesture(perform: onOpenAudioSettings)

            Button(action: onCycleLoop) {
                Image(systemName: state.loopMode == .ayah ? "repeat.1" : "repeat")
                    .font(.system(size: 13, weight: state.loopMode == .off ? .regular : .semibold))
                    .foregroundStyle(state.loopMode == .off ? Color("SecondaryText").opacity(0.75) : Color("Accent"))
                    .frame(width: 28, height: 28)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Loop: \(state.loopMode.label)")

            Button(action: onPrevious) {
                Image(systemName: "backward.end.fill")
                    .font(.system(size: 12))
                    .foregroundStyle(Color("SecondaryText"))
                    .frame(width: 28, height: 28)
            }
            .buttonStyle(.plain)

            Button(action: onTogglePlayPause) {
                ZStack {
                    Circle().fill(Color("Accent")).frame(width: 34, height: 34)
                    if state.isBuffering {
                        ProgressView()
                            .tint(Color("Background"))
                            .scaleEffect(0.72)
                    } else {
                        Image(systemName: state.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 12))
                            .foregroundStyle(Color("Background"))
                    }
                }
            }
            .buttonStyle(.plain)

            Button(action: onNext) {
                Image(systemName: "forward.end.fill")
                    .font(.system(size: 12))
                    .foregroundStyle(Color("SecondaryText"))
                    .frame(width: 28, height: 28)
            }
            .buttonStyle(.plain)

            Button(action: onClose) {
                Image(systemName: "xmark")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(Color("SecondaryText").opacity(0.8))
                    .frame(width: 24, height: 24)
            }
            .buttonStyle(.plain)
        }
        .padding(.leading, 14)
        .padding(.trailing, 8)
        .padding(.vertical, 10)
        .background(Color("Card"), in: RoundedRectangle(cornerRadius: 20))
        .overlay(
            RoundedRectangle(cornerRadius: 20)
                .stroke(Color("PrimaryText").opacity(0.1), lineWidth: 0.75)
        )
        .padding(.horizontal, 14)
        .padding(.vertical, 6)
    }
}

struct AudioSettingsSheet: View {
    let store: AudioStore
    private let speeds: [PlaybackSpeed] = [.normal, .fast, .double]
    private let loops: [LoopMode] = [.off, .surah, .ayah]
    private let reciters: [Reciter] = [.alafasy, .husary, .minshawi, .sudais]

    var body: some View {
        let state = store.state
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text("Audio")
                    .font(.system(size: 20, design: .serif))
                    .foregroundStyle(Color("PrimaryText"))

                VStack(alignment: .leading, spacing: 6) {
                    Text("SPEED")
                        .font(.system(size: 11))
                        .tracking(0.8)
                        .foregroundStyle(Color("SecondaryText"))
                    HStack(spacing: 4) {
                        ForEach(speeds, id: \.self) { speed in
                            let selected = speed == state.playbackSpeed
                            Button { store.setPlaybackSpeed(speed) } label: {
                                Text(speed.label)
                                    .font(.system(size: 14, weight: selected ? .semibold : .regular))
                                    .foregroundStyle(selected ? Color("Accent") : Color("SecondaryText"))
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(selected ? Color("Accent").opacity(0.15) : .clear, in: Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(4)
                    .background(Color("Background"), in: Capsule())
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text("LOOP")
                        .font(.system(size: 11))
                        .tracking(0.8)
                        .foregroundStyle(Color("SecondaryText"))
                    HStack(spacing: 4) {
                        ForEach(loops, id: \.self) { mode in
                            let selected = mode == state.loopMode
                            Button { store.setLoopMode(mode) } label: {
                                Text(mode.label)
                                    .font(.system(size: 14, weight: selected ? .semibold : .regular))
                                    .foregroundStyle(selected ? Color("Accent") : Color("SecondaryText"))
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(selected ? Color("Accent").opacity(0.15) : .clear, in: Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(4)
                    .background(Color("Background"), in: Capsule())
                }

                Text("RECITER")
                    .font(.system(size: 11))
                    .tracking(0.8)
                    .foregroundStyle(Color("SecondaryText"))

                VStack(spacing: 0) {
                    ForEach(Array(reciters.enumerated()), id: \.element.id) { idx, reciter in
                        let selected = reciter == state.reciter
                        Button { store.selectReciter(reciter) } label: {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(reciter.displayName)
                                        .font(.system(size: 15, weight: selected ? .medium : .regular))
                                        .foregroundStyle(selected ? Color("Accent") : Color("PrimaryText"))
                                    Text(reciter.subtitle)
                                        .font(.system(size: 12))
                                        .foregroundStyle(Color("SecondaryText"))
                                }
                                Spacer()
                                if selected {
                                    Image(systemName: "checkmark")
                                        .font(.system(size: 14, weight: .medium))
                                        .foregroundStyle(Color("Accent"))
                                }
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, 12)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        if idx < reciters.count - 1 {
                            Rectangle()
                                .fill(Color("PrimaryText").opacity(0.1))
                                .frame(height: 0.5)
                                .padding(.horizontal, 16)
                        }
                    }
                }
                .background(Color("Background"), in: RoundedRectangle(cornerRadius: 18))

                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Audio storage")
                            .font(.system(size: 15))
                            .foregroundStyle(Color("PrimaryText"))
                        Text("\(formatCacheBytes(state.cacheSizeBytes)) stored on device")
                            .font(.system(size: 12))
                            .foregroundStyle(Color("SecondaryText"))
                    }
                    Spacer()
                    if state.cacheSizeBytes > 0 {
                        Button("Clear") { store.clearCache() }
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(Color("Accent"))
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(Color("Accent").opacity(0.15), in: Capsule())
                            .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .background(Color("Background"), in: RoundedRectangle(cornerRadius: 18))
            }
            .padding(24)
        }
    }
}
