import Shared
import SwiftUI

private let timeStyle = Date.FormatStyle(date: .omitted, time: .shortened)

private func formatTime(_ millis: Int64) -> String {
    Date(timeIntervalSince1970: Double(millis) / 1000).formatted(timeStyle)
}

private func formatCountdown(_ millis: Int64) -> String {
    let total = Int(max(millis, 0) / 1000)
    return String(format: "%02d:%02d:%02d", total / 3600, (total % 3600) / 60, total % 60)
}

private extension PrayerName {
    var title: String {
        switch self {
        case .fajr: "Fajr"
        case .sunrise: "Sunrise"
        case .dhuhr: "Dhuhr"
        case .asr: "Asr"
        case .maghrib: "Maghrib"
        case .isha: "Isha"
        }
    }
}

private extension PrayerMethod {
    var title: String {
        switch self {
        case .karachi: "Karachi"
        case .mwl: "Muslim World League"
        case .isna: "ISNA"
        case .ummAlQura: "Umm al-Qura"
        case .dubai: "Dubai"
        case .egyptian: "Egyptian"
        case .jaafri: "Jaafri (Twelver)"
        }
    }
}

private extension AsrMadhab {
    var title: String {
        switch self {
        case .hanafi: "Hanafi"
        case .shafi: "Shafi'i"
        }
    }
}

struct PrayerView: View {
    let store: PrayerStore
    @State private var showMethod = false
    @State private var showQibla = false

    var body: some View {
        let state = store.state
        ZStack {
            Color("Background").ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    header(state)
                    hero(state.snapshot)
                    schedule(state.snapshot)
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 16)
            }
        }
        .sheet(isPresented: $showMethod) {
            MethodSheet(store: store)
                .presentationDetents([.medium, .large])
                .presentationBackground(Color("Card"))
        }
        .sheet(isPresented: $showQibla) {
            QiblaSheet(store: store)
                .presentationDetents([.medium])
                .presentationBackground(Color("Card"))
        }
    }

    private func header(_ state: PrayerUiState) -> some View {
        let settings = state.settings
        return VStack(alignment: .leading, spacing: 10) {
            Button(action: store.refreshLocation) {
                HStack(spacing: 8) {
                    Text(store.isLocating ? "Locating…" : settings.cityName)
                        .font(.system(size: 28, weight: .medium, design: .serif))
                        .foregroundStyle(Color("PrimaryText"))
                    if settings.isDefaultLocation && !store.isLocating {
                        Text("Set location")
                            .font(.system(size: 11))
                            .foregroundStyle(Color("Accent"))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(Color("Accent").opacity(0.15), in: Capsule())
                    }
                }
            }
            .buttonStyle(.plain)
            HStack(spacing: 8) {
                pill("\(settings.method.title) · \(settings.madhab.title)") { showMethod = true }
                pill("Qibla \(Int(state.snapshot.qiblaBearing.rounded()))°") { showQibla = true }
            }
        }
    }

    private func pill(_ text: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(text)
                .font(.system(size: 13))
                .foregroundStyle(Color("PrimaryText"))
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(Color("Card"), in: Capsule())
        }
        .buttonStyle(.plain)
    }

    private func hero(_ snap: PrayerSnapshot) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(snap.isNextPrayerTomorrow ? "NEXT · TOMORROW" : "NEXT PRAYER")
                .font(.system(size: 12))
                .tracking(1.5)
                .foregroundStyle(Color("SecondaryText"))
            Text(snap.nextPrayer.title)
                .font(.system(size: 40, design: .serif))
                .foregroundStyle(Color("PrimaryText"))
            Text(formatTime(snap.nextPrayerEpochMillis))
                .font(.system(size: 16))
                .foregroundStyle(Color("SecondaryText"))
            Text(formatCountdown(snap.remainingMillis))
                .font(.system(size: 44, weight: .light, design: .monospaced))
                .foregroundStyle(Color("Accent"))
                .contentTransition(.numericText())
            if let current = snap.currentPrayer {
                Text("\(current.title) time is active")
                    .font(.system(size: 12))
                    .foregroundStyle(Color("Accent"))
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background(Color("Accent").opacity(0.15), in: Capsule())
                    .padding(.top, 6)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(24)
        .background(Color("Card"), in: RoundedRectangle(cornerRadius: 24))
    }

    private func schedule(_ snap: PrayerSnapshot) -> some View {
        VStack(spacing: 0) {
            ForEach(
                [PrayerName.fajr, .sunrise, .dhuhr, .asr, .maghrib, .isha],
                id: \.self
            ) { name in
                row(
                    title: name.title,
                    millis: snap.schedule.timeOf(name: name),
                    muted: name == .sunrise,
                    highlighted: name == snap.nextPrayer && !snap.isNextPrayerTomorrow,
                    active: name == snap.currentPrayer
                )
            }
            row(
                title: "Last third of night",
                millis: snap.schedule.lastThirdOfNightEpochMillis,
                muted: true,
                highlighted: false,
                active: false
            )
        }
        .padding(.vertical, 8)
        .background(Color("Card"), in: RoundedRectangle(cornerRadius: 24))
    }

    private func row(title: String, millis: Int64, muted: Bool, highlighted: Bool, active: Bool) -> some View {
        let color: Color = highlighted || active ? Color("Accent") : (muted ? Color("SecondaryText") : Color("PrimaryText"))
        return HStack {
            Text(title)
            Spacer()
            if active {
                Circle().fill(Color("Accent")).frame(width: 6, height: 6)
            }
            Text(formatTime(millis))
        }
        .font(.system(size: 17))
        .foregroundStyle(color)
        .padding(.horizontal, 14)
        .padding(.vertical, 14)
        .background(highlighted ? Color("Accent").opacity(0.15) : .clear, in: RoundedRectangle(cornerRadius: 16))
        .padding(.horizontal, 8)
    }
}

private struct MethodSheet: View {
    let store: PrayerStore

    var body: some View {
        let settings = store.state.settings
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                title("Calculation method")
                ForEach(
                    [PrayerMethod.karachi, .mwl, .isna, .ummAlQura, .dubai, .egyptian, .jaafri],
                    id: \.self
                ) { method in
                    option(method.title, selected: method == settings.method) { store.setMethod(method) }
                }
                title("Asr (madhab)").padding(.top, 12)
                ForEach([AsrMadhab.hanafi, .shafi], id: \.self) { madhab in
                    option(madhab.title, selected: madhab == settings.madhab) { store.setMadhab(madhab) }
                }
                if settings.method == .jaafri {
                    Text("Jaafri (Twelver): 16° Fajr · 4° Maghrib · 14° Isha (Leva Institute, Qom). Asr typically uses Shafi'i.")
                        .font(.system(size: 12))
                        .foregroundStyle(Color("SecondaryText"))
                        .padding(.horizontal, 24)
                        .padding(.vertical, 8)
                }
            }
            .padding(.vertical, 20)
        }
    }

    private func title(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 20, design: .serif))
            .foregroundStyle(Color("PrimaryText"))
            .padding(.horizontal, 24)
            .padding(.vertical, 8)
    }

    private func option(_ text: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack {
                Text(text)
                Spacer()
                if selected { Image(systemName: "checkmark") }
            }
            .font(.system(size: 16))
            .foregroundStyle(selected ? Color("Accent") : Color("PrimaryText"))
            .padding(.horizontal, 24)
            .padding(.vertical, 12)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private struct QiblaSheet: View {
    let store: PrayerStore

    var body: some View {
        let bearing = store.state.snapshot.qiblaBearing
        let heading = store.heading
        let relative = heading.map { (bearing - $0 + 540).truncatingRemainder(dividingBy: 360) - 180 }
        let aligned = relative.map { abs($0) <= 3 } ?? false
        let needle: Color = aligned ? Color("Accent") : Color("PrimaryText")

        VStack(spacing: 16) {
            Text("Qibla")
                .font(.system(size: 20, design: .serif))
                .foregroundStyle(Color("PrimaryText"))
            ZStack {
                Circle().stroke(Color("SecondaryText").opacity(0.35), lineWidth: 2)
                Capsule().fill(needle).frame(width: 6, height: 95).offset(y: -47)
                Circle().fill(needle).frame(width: 16, height: 16).offset(y: -95)
                Circle().fill(Color("SecondaryText").opacity(0.35)).frame(width: 10, height: 10)
            }
            .frame(width: 220, height: 220)
            .rotationEffect(.degrees(relative ?? bearing))
            .animation(.easeOut(duration: 0.15), value: relative)
            Text("\(Int(bearing.rounded()))°")
                .font(.system(size: 36, weight: .light))
                .foregroundStyle(aligned ? Color("Accent") : Color("PrimaryText"))
            Text(heading == nil ? "Waiting for compass — needle shows bearing from north"
                 : aligned ? "Aligned with the Qibla" : "Turn until the needle points up")
                .font(.system(size: 14))
                .foregroundStyle(aligned ? Color("Accent") : Color("SecondaryText"))
        }
        .padding(.top, 24)
        .frame(maxWidth: .infinity)
        .onAppear { store.startHeading() }
        .onDisappear { store.stopHeading() }
    }
}
