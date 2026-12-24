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
    let onOpenCurrentSurah: () -> Void
    let onOpenReciterSheet: () -> Void
    let onTogglePlayPause: () -> Void
    let onPrevious: () -> Void
    let onNext: () -> Void
    let onClose: () -> Void

    var body: some View {
        HStack(spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text("\(state.currentSurahName ?? "Surah") · \(state.currentAyahNumber?.intValue ?? 1)/\(state.totalAyahs)")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(Color("PrimaryText"))
                        .lineLimit(1)
                    if state.isSurahFullyCached {
                        Circle()
                            .fill(Color("Accent"))
                            .frame(width: 6, height: 6)
                    }
                }
                .contentShape(Rectangle())
                .onTapGesture(perform: onOpenCurrentSurah)

                Text(subtitle)
                    .font(.system(size: 12))
                    .foregroundStyle(state.errorMessage != nil ? Color.red : Color("SecondaryText"))
                    .lineLimit(1)
                    .contentShape(Rectangle())
                    .onTapGesture(perform: onOpenReciterSheet)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            Button(action: onPrevious) {
                Image(systemName: "backward.end.fill")
                    .font(.system(size: 13))
                    .foregroundStyle(Color("SecondaryText"))
                    .frame(width: 30, height: 30)
            }
            .buttonStyle(.plain)

            Button(action: onTogglePlayPause) {
                ZStack {
                    Circle().fill(Color("Accent")).frame(width: 36, height: 36)
                    if state.isBuffering {
                        ProgressView()
                            .tint(Color("Background"))
                            .scaleEffect(0.75)
                    } else {
                        Image(systemName: state.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 13))
                            .foregroundStyle(Color("Background"))
                    }
                }
            }
            .buttonStyle(.plain)

            Button(action: onNext) {
                Image(systemName: "forward.end.fill")
                    .font(.system(size: 13))
                    .foregroundStyle(Color("SecondaryText"))
                    .frame(width: 30, height: 30)
            }
            .buttonStyle(.plain)

            Button(action: onClose) {
                Image(systemName: "xmark")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(Color("SecondaryText").opacity(0.8))
                    .frame(width: 26, height: 26)
            }
            .buttonStyle(.plain)
        }
        .padding(.leading, 14)
        .padding(.trailing, 10)
        .padding(.vertical, 10)
        .background(Color("Card"), in: RoundedRectangle(cornerRadius: 20))
        .overlay(
            RoundedRectangle(cornerRadius: 20)
                .stroke(Color("PrimaryText").opacity(0.1), lineWidth: 0.75)
        )
        .padding(.horizontal, 14)
        .padding(.vertical, 6)
    }

    private var subtitle: String {
        if let err = state.errorMessage {
            return err
        }
        if state.isSurahFullyCached {
            return "\(state.reciter.displayName) · Offline"
        }
        if state.cachedAyahCount > 0 {
            return "\(state.reciter.displayName) · Cached \(state.cachedAyahCount)/\(state.totalAyahs)"
        }
        return state.reciter.displayName
    }
}

struct AudioSettingsSheet: View {
    let store: AudioStore

    var body: some View {
        let state = store.state
        VStack(alignment: .leading, spacing: 14) {
            Text("Reciter")
                .font(.system(size: 20, design: .serif))
                .foregroundStyle(Color("PrimaryText"))

            VStack(spacing: 0) {
                let reciters: [Reciter] = [.alafasy, .husary, .minshawi, .sudais]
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
                        .padding(.vertical, 13)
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
                    Text("Offline audio cache")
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
            .padding(.vertical, 13)
            .background(Color("Background"), in: RoundedRectangle(cornerRadius: 18))

            Spacer(minLength: 0)
        }
        .padding(24)
    }
}
