import Shared
import SwiftUI

private let timeStyle = Date.FormatStyle(date: .omitted, time: .shortened)

private let hijriFormatter: DateFormatter = {
    var calendar = Calendar(identifier: .islamicUmmAlQura)
    calendar.locale = Locale(identifier: "en_US")
    let formatter = DateFormatter()
    formatter.calendar = calendar
    formatter.locale = Locale(identifier: "en_US")
    formatter.dateFormat = "d MMMM yyyy"
    return formatter
}()

private let obligatoryPrayers: [PrayerName] = [.fajr, .dhuhr, .asr, .maghrib, .isha]

private func formatTime(_ millis: Int64) -> String {
    Date(timeIntervalSince1970: Double(millis) / 1000).formatted(timeStyle)
}

private func formatHijriDate(_ millis: Int64) -> String {
    hijriFormatter.string(from: Date(timeIntervalSince1970: Double(millis) / 1000))
}

private func hijriDayOfMonth(_ millis: Int64) -> Int {
    let calendar = Calendar(identifier: .islamicUmmAlQura)
    return calendar.component(.day, from: Date(timeIntervalSince1970: Double(millis) / 1000))
}

private func formatCountdown(_ millis: Int64) -> String {
    let totalSeconds = max(millis, 0) / 1000
    if totalSeconds <= 0 { return "Now" }
    if totalSeconds < 60 { return "in \(totalSeconds)s" }
    let totalMinutes = totalSeconds / 60
    let hours = totalMinutes / 60
    let minutes = totalMinutes % 60
    if hours == 0 { return "in \(minutes)m" }
    if minutes == 0 { return "in \(hours)h" }
    return "in \(hours)h \(minutes)m"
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

    var rowSymbol: String {
        switch self {
        case .fajr: "moon"
        case .sunrise: "sunrise"
        case .dhuhr: "sun.max"
        case .asr: "sun.min"
        case .maghrib: "sunset"
        case .isha: "moon"
        }
    }

    func iconColor(dark: Bool) -> Color {
        switch self {
        case .fajr: Color("Accent")
        case .sunrise, .dhuhr: dark ? Color(hex: 0xE3B34C) : Color(hex: 0xA87D14)
        case .asr: dark ? Color(hex: 0xE09145) : Color(hex: 0xB5651D)
        case .maghrib: dark ? Color(hex: 0xD97E52) : Color(hex: 0xA84E24)
        case .isha: dark ? Color(hex: 0x8F9CE0) : Color(hex: 0x4B588E)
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
        case .jaafri: "Ja'fari (Ithna Ashari)"
        }
    }
}

private extension AsrMadhab {
    var title: String {
        switch self {
        case .hanafi: "Hanafi"
        case .shafi: "Standard"
        }
    }

    var subtitle: String? {
        switch self {
        case .hanafi: nil
        case .shafi: "Shafi'i, Maliki, Hanbali"
        }
    }
}

private extension PrayerAlertMode {
    var title: String {
        switch self {
        case .adhan: "Adhan"
        case .ringtone: "Ringtone"
        case .tone: "Tone"
        case .silent: "Silent"
        case .off: "Off"
        }
    }
}

private let alertModeOptions: [PrayerAlertMode] = [.adhan, .ringtone, .tone, .silent, .off]

private struct AlertSheetTarget: Identifiable {
    let prayer: PrayerName
    var id: String { prayer.name }
}

struct PrayerView: View {
    let store: PrayerStore
    @Environment(\.colorScheme) private var colorScheme
    @State private var showMethod = false
    @State private var showQibla = false
    @State private var selectedAlertTarget: AlertSheetTarget?

    private var isDark: Bool { colorScheme == .dark }

    var body: some View {
        let state = store.state
        ZStack {
            Color("Background").ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    header(state)
                    heroCard(state.snapshot)
                    scheduleList(state)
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
        .sheet(item: $selectedAlertTarget) { target in
            PrayerAlertSheet(store: store, prayer: target.prayer)
                .presentationDetents([.medium, .large])
                .presentationBackground(Color("Card"))
        }
    }

    private func header(_ state: PrayerUiState) -> some View {
        let settings = state.settings
        let bearingInt = Int(state.snapshot.qiblaBearing.rounded())
        let hijri = formatHijriDate(state.snapshot.nowEpochMillis)

        return HStack(alignment: .center, spacing: 12) {
            Button(action: store.refreshLocation) {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(store.isLocating ? "Locating…" : settings.cityName)
                            .font(.system(size: 30, weight: .semibold, design: .serif))
                            .foregroundStyle(Color("PrimaryText"))
                            .lineLimit(1)
                        Image(systemName: "chevron.down")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(Color("SecondaryText"))
                            .padding(.top, 3)
                    }
                    HStack(spacing: 6) {
                        Text(hijri)
                            .font(.system(size: 13))
                            .foregroundStyle(Color("SecondaryText"))
                            .lineLimit(1)
                        if settings.isDefaultLocation && !store.isLocating {
                            Text("· Set location")
                                .font(.system(size: 12, weight: .medium))
                                .foregroundStyle(Color("Accent"))
                        }
                    }
                }
                .frame(minHeight: 44, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Spacer(minLength: 4)

            Button { showQibla = true } label: {
                HStack(spacing: 6) {
                    Image(systemName: "location.north.circle")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(Color("Accent"))
                    Text("\(bearingInt)°")
                        .font(.system(size: 14, weight: .semibold))
                        .monospacedDigit()
                        .foregroundStyle(Color("PrimaryText"))
                }
                .padding(.horizontal, 14)
                .frame(minHeight: 44)
                .background(Color("Card"), in: Capsule())
                .overlay(
                    Capsule()
                        .stroke(Color("PrimaryText").opacity(0.1), lineWidth: 0.75)
                )
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Qibla, \(bearingInt) degrees")
        }
    }

    private func heroCard(_ snap: PrayerSnapshot) -> some View {
        let skyPhase = snap.progress.skyPhase
        let hijriDay = hijriDayOfMonth(snap.nowEpochMillis)
        let topColor = Color("Accent").opacity(isDark ? 0.16 : 0.13)
        let bottomTint: Color = switch skyPhase {
        case .fajrToSunrise:
            (isDark ? Color(hex: 0x9C7A68) : Color(hex: 0xE5BCA4)).opacity(isDark ? 0.08 : 0.14)
        case .sunriseToAsr:
            (isDark ? Color(hex: 0x5D89A3) : Color(hex: 0xBBD6E8)).opacity(isDark ? 0.06 : 0.12)
        case .asrToMaghrib:
            (isDark ? Color(hex: 0xC2914E) : Color(hex: 0xEBC88A)).opacity(isDark ? 0.09 : 0.16)
        case .maghribToIsha:
            (isDark ? Color(hex: 0x8A5872) : Color(hex: 0xD5A5B2)).opacity(isDark ? 0.10 : 0.14)
        case .ishaToLastThird, .lastThirdToFajr:
            (isDark ? Color(hex: 0x28426B) : Color(hex: 0x9FB0CA)).opacity(isDark ? 0.10 : 0.11)
        }

        return VStack(alignment: .leading, spacing: 16) {
            HStack(alignment: .top, spacing: 12) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(snap.isNextPrayerTomorrow ? "Next · Tomorrow" : "Next prayer")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(Color("SecondaryText"))
                    Text(snap.nextPrayer.title)
                        .font(.system(size: 48, weight: .semibold, design: .serif))
                        .foregroundStyle(Color("PrimaryText"))
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                    Text(formatTime(snap.nextPrayerEpochMillis))
                        .font(.system(size: 17))
                        .monospacedDigit()
                        .foregroundStyle(Color("SecondaryText"))
                    Text(formatCountdown(snap.remainingMillis))
                        .font(.system(size: 28, weight: .semibold, design: .serif))
                        .monospacedDigit()
                        .foregroundStyle(Color("Accent"))
                        .contentTransition(.numericText())
                        .padding(.top, 10)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                PrayerArchIllustration(
                    skyPhase: skyPhase,
                    skyProgress: snap.progress.skyProgress,
                    hijriDay: hijriDay,
                    isDark: isDark
                )
                .frame(width: 96, height: 132)
            }

            intervalProgressBar(snap)
        }
        .padding(20)
        .background {
            ZStack {
                Color("Card")
                LinearGradient(
                    colors: [topColor, bottomTint],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
                .animation(.easeInOut(duration: 0.6), value: skyPhase)
            }
            .clipShape(RoundedRectangle(cornerRadius: 28, style: .continuous))
        }
        .overlay(
            RoundedRectangle(cornerRadius: 28, style: .continuous)
                .stroke(Color("PrimaryText").opacity(0.09), lineWidth: 0.75)
        )
    }

    private func intervalProgressBar(_ snap: PrayerSnapshot) -> some View {
        let progress = snap.progress
        let fraction = min(max(progress.fraction, 0), 1)
        let centerText: String = {
            if let lastThird = progress.lastThirdEpochMillis {
                let formatted = formatTime(lastThird.int64Value)
                return progress.isInLastThird ? "Last third since \(formatted)" : "Last third at \(formatted)"
            }
            if let current = snap.currentPrayer {
                return "\(current.title) active"
            }
            return "\(snap.nextPrayer.title) next"
        }()
        let emphasizeCenter = progress.isInLastThird || snap.currentPrayer != nil

        return VStack(spacing: 8) {
            GeometryReader { geo in
                let thumbSize: CGFloat = 14
                let trackHeight: CGFloat = 6
                let usable = max(geo.size.width - thumbSize, 0)
                let offset = usable * fraction

                ZStack(alignment: .leading) {
                    Capsule()
                        .fill(Color("PrimaryText").opacity(0.14))
                        .frame(height: trackHeight)
                    Capsule()
                        .fill(Color("Accent"))
                        .frame(width: offset + thumbSize / 2, height: trackHeight)
                    Circle()
                        .fill(Color("Accent"))
                        .frame(width: thumbSize, height: thumbSize)
                        .offset(x: offset)
                }
                .frame(height: thumbSize)
            }
            .frame(height: 14)

            HStack {
                Text(progress.startName.title)
                    .foregroundStyle(Color("SecondaryText"))
                Spacer(minLength: 4)
                Text(centerText)
                    .fontWeight(emphasizeCenter ? .semibold : .medium)
                    .foregroundStyle(emphasizeCenter ? Color("Accent") : Color("SecondaryText"))
                    .monospacedDigit()
                    .lineLimit(1)
                Spacer(minLength: 4)
                Text(progress.endName.title)
                    .foregroundStyle(Color("SecondaryText"))
            }
            .font(.system(size: 12))
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(progress.startName.title) to \(progress.endName.title), \(centerText)")
    }

    private func scheduleList(_ state: PrayerUiState) -> some View {
        let snap = state.snapshot
        let settings = state.settings
        let notifications = state.notifications
        let sunriseTime = formatTime(snap.schedule.timeOf(name: .sunrise))
        let lastThirdTime = formatTime(snap.schedule.lastThirdOfNightEpochMillis)

        return VStack(alignment: .leading, spacing: 2) {
            if !notifications.hasSeenTapHint {
                Text("Tap a prayer to set its alert.")
                    .font(.system(size: 12))
                    .foregroundStyle(Color("SecondaryText"))
                    .padding(.horizontal, 12)
                    .padding(.vertical, 4)
            }

            ForEach(obligatoryPrayers, id: \.self) { name in
                let millis = snap.schedule.timeOf(name: name)
                let isNext = name == snap.nextPrayer && !snap.isNextPrayerTomorrow
                let isCurrent = name == snap.currentPrayer
                let isPast = millis < snap.nowEpochMillis && !isCurrent && !isNext
                let alertEnabled = notifications.forPrayer(prayer: name).isEnabledFor(prayer: name)
                let subtitle: String? = switch name {
                case .fajr: "Ends at sunrise, \(sunriseTime)"
                case .isha: "Last third at \(lastThirdTime)"
                default: nil
                }

                prayerRow(
                    name: name,
                    timeText: formatTime(millis),
                    subtitle: subtitle,
                    isNext: isNext,
                    active: isCurrent,
                    past: isPast,
                    alertEnabled: alertEnabled
                ) {
                    store.markAlertHintSeen()
                    selectedAlertTarget = AlertSheetTarget(prayer: name)
                }
            }

            Rectangle()
                .fill(Color("PrimaryText").opacity(0.1))
                .frame(height: 0.75)
                .padding(.top, 6)

            Button { showMethod = true } label: {
                HStack(spacing: 12) {
                    Text("\(settings.method.title) method, \(settings.madhab.title) Asr")
                        .font(.system(size: 13))
                        .foregroundStyle(Color("SecondaryText"))
                        .lineLimit(1)
                    Spacer()
                    Text("Change ›")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(Color("Accent"))
                }
                .padding(.horizontal, 12)
                .frame(minHeight: 44)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
    }

    private func prayerRow(
        name: PrayerName,
        timeText: String,
        subtitle: String?,
        isNext: Bool,
        active: Bool,
        past: Bool,
        alertEnabled: Bool,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: name.rowSymbol)
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(name.iconColor(dark: isDark))
                    .frame(width: 24, alignment: .center)

                VStack(alignment: .leading, spacing: 1) {
                    HStack(spacing: 7) {
                        Text(name.title)
                            .font(.system(size: 17, weight: active ? .semibold : .medium))
                            .foregroundStyle(Color("PrimaryText"))
                        if active {
                            Circle()
                                .fill(Color("Accent"))
                                .frame(width: 6, height: 6)
                        }
                        if !alertEnabled {
                            Image(systemName: "bell.slash")
                                .font(.system(size: 12, weight: .medium))
                                .foregroundStyle(Color("SecondaryText").opacity(0.75))
                        }
                    }
                    if let subtitle {
                        Text(subtitle)
                            .font(.system(size: 12))
                            .monospacedDigit()
                            .foregroundStyle(Color("SecondaryText"))
                    }
                }

                Spacer()

                Text(timeText)
                    .font(.system(size: 17, weight: (active || isNext) ? .semibold : .regular))
                    .monospacedDigit()
                    .foregroundStyle(isNext ? Color("Accent") : Color("PrimaryText"))
            }
            .padding(.horizontal, 12)
            .padding(.vertical, subtitle != nil ? 10 : 13)
            .background(
                active ? Color("Accent").opacity(isDark ? 0.18 : 0.13) : .clear,
                in: RoundedRectangle(cornerRadius: 14, style: .continuous)
            )
            .contentShape(Rectangle())
            .opacity(past ? 0.68 : 1.0)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(alertEnabled ? "\(name.title), \(timeText)" : "\(name.title), \(timeText), alert off")
    }
}

private struct ArchStarSpec {
    let x: CGFloat
    let y: CGFloat
    let r: CGFloat
    let alpha: Double
    let extra: Bool
}

private let archStars: [ArchStarSpec] = [
    ArchStarSpec(x: 0.24, y: 0.27, r: 1.2, alpha: 0.85, extra: false),
    ArchStarSpec(x: 0.41, y: 0.19, r: 0.9, alpha: 0.70, extra: false),
    ArchStarSpec(x: 0.62, y: 0.22, r: 1.3, alpha: 0.90, extra: false),
    ArchStarSpec(x: 0.77, y: 0.34, r: 0.9, alpha: 0.72, extra: false),
    ArchStarSpec(x: 0.32, y: 0.39, r: 0.85, alpha: 0.65, extra: true),
    ArchStarSpec(x: 0.55, y: 0.34, r: 1.0, alpha: 0.78, extra: true),
    ArchStarSpec(x: 0.20, y: 0.44, r: 1.1, alpha: 0.80, extra: true),
    ArchStarSpec(x: 0.70, y: 0.15, r: 0.85, alpha: 0.65, extra: true),
    ArchStarSpec(x: 0.49, y: 0.46, r: 0.8, alpha: 0.60, extra: true),
    ArchStarSpec(x: 0.81, y: 0.48, r: 0.95, alpha: 0.70, extra: true),
]

private func hijriMoonPath(center: CGPoint, radius: CGFloat, hijriDay: Int) -> (lit: Path, isFull: Bool, isNew: Bool) {
    let age = min(max(Double(hijriDay) - 0.5, 0.5), 29.5)
    let p = age / 29.530588
    let cosTheta = cos(2.0 * Double.pi * p)
    let waxing = p <= 0.5

    if cosTheta < -0.96 {
        let full = Path(ellipseIn: CGRect(x: center.x - radius, y: center.y - radius, width: radius * 2, height: radius * 2))
        return (full, true, false)
    }
    if cosTheta > 0.96 {
        return (Path(), false, true)
    }

    let rx = max(CGFloat(abs(cosTheta)) * radius, 0.01)
    var path = Path()
    let steps = 32
    // Outer semicircular limb (top -> side -> bottom)
    for i in 0...steps {
        let t = Double(i) / Double(steps)
        let angle = -Double.pi / 2.0 + t * (waxing ? Double.pi : -Double.pi)
        let pt = CGPoint(x: center.x + CGFloat(cos(angle)) * radius, y: center.y + CGFloat(sin(angle)) * radius)
        if i == 0 {
            path.move(to: pt)
        } else {
            path.addLine(to: pt)
        }
    }
    // Inner elliptical terminator (bottom -> top)
    let terminatorRight = waxing ? (cosTheta >= 0) : (cosTheta < 0)
    for i in 1...steps {
        let t = Double(i) / Double(steps)
        let angle = Double.pi / 2.0 + t * (terminatorRight ? -Double.pi : Double.pi)
        let pt = CGPoint(x: center.x + CGFloat(cos(angle)) * rx, y: center.y + CGFloat(sin(angle)) * radius)
        path.addLine(to: pt)
    }
    path.closeSubpath()
    return (path, false, false)
}

private struct PrayerArchIllustration: View {
    let skyPhase: SkyPhase
    let skyProgress: Double
    let hijriDay: Int
    let isDark: Bool

    var body: some View {
        let p = min(max(skyProgress, 0), 1)
        let isNight = skyPhase == .ishaToLastThird || skyPhase == .lastThirdToFajr

        let skyColors: [Color] = switch skyPhase {
        case .fajrToSunrise:
            isDark
                ? [Color(hex: 0x1E254D), Color(hex: 0x4F4670), Color(hex: 0xAA7D68)]
                : [Color(hex: 0x2E3A70), Color(hex: 0x816FA1), Color(hex: 0xEAB79B)]
        case .sunriseToAsr:
            isDark
                ? [Color(hex: 0x2C506B), Color(hex: 0x4B708A), Color(hex: 0x7090A3)]
                : [Color(hex: 0x6AA4CE), Color(hex: 0x9AC4E0), Color(hex: 0xD5E8F3)]
        case .asrToMaghrib:
            isDark
                ? [Color(hex: 0x475769), Color(hex: 0x9C7B4F), Color(hex: 0xB5784B)]
                : [Color(hex: 0x7B9FB8), Color(hex: 0xE7C284), Color(hex: 0xF2B87E)]
        case .maghribToIsha:
            isDark
                ? [Color(hex: 0x272042), Color(hex: 0x5D3953), Color(hex: 0x8E5850)]
                : [Color(hex: 0x3E3366), Color(hex: 0x96597B), Color(hex: 0xDF927D)]
        case .ishaToLastThird:
            isDark
                ? [Color(hex: 0x0E1A36), Color(hex: 0x18294C), Color(hex: 0x223659)]
                : [Color(hex: 0x17274D), Color(hex: 0x233A68), Color(hex: 0x334E7F)]
        case .lastThirdToFajr:
            isDark
                ? [Color(hex: 0x070E20), Color(hex: 0x0D1833), Color(hex: 0x142240)]
                : [Color(hex: 0x0C162E), Color(hex: 0x142447), Color(hex: 0x1E3259)]
        }

        let borderColor = isDark
            ? Color(hex: 0xA28C63).opacity(0.55)
            : Color(hex: 0xC2A26E).opacity(0.85)
        let domeColor: Color = isNight
            ? (isDark ? Color(hex: 0x1F4D3B) : Color(hex: 0x1E4434))
            : (isDark ? Color(hex: 0x346E55) : Color(hex: 0x275B43))
        let minaretColor: Color = isNight
            ? (isDark ? Color(hex: 0x173A2C) : Color(hex: 0x2A5844))
            : (isDark ? Color(hex: 0x275541) : Color(hex: 0x3C7259))
        let doorwayColor: Color = isNight
            ? (isDark ? Color(hex: 0x2C261F) : Color(hex: 0xDCC9A9))
            : (isDark ? Color(hex: 0x1C1B19) : Color(hex: 0xEFE4D2))

        Canvas { context, size in
            let w = size.width
            let h = size.height

            let arch = Path { path in
                path.move(to: CGPoint(x: w * 0.06, y: h))
                path.addLine(to: CGPoint(x: w * 0.06, y: h * 0.39))
                path.addCurve(
                    to: CGPoint(x: w * 0.50, y: h * 0.04),
                    control1: CGPoint(x: w * 0.06, y: h * 0.20),
                    control2: CGPoint(x: w * 0.36, y: h * 0.14)
                )
                path.addCurve(
                    to: CGPoint(x: w * 0.94, y: h * 0.39),
                    control1: CGPoint(x: w * 0.64, y: h * 0.14),
                    control2: CGPoint(x: w * 0.94, y: h * 0.20)
                )
                path.addLine(to: CGPoint(x: w * 0.94, y: h))
                path.closeSubpath()
            }

            context.drawLayer { layer in
                layer.clip(to: arch)
                layer.fill(
                    Path(CGRect(origin: .zero, size: size)),
                    with: .linearGradient(
                        Gradient(colors: skyColors),
                        startPoint: CGPoint(x: w / 2, y: 0),
                        endPoint: CGPoint(x: w / 2, y: h)
                    )
                )

                // Stars across dawn, dusk, night and last third
                let (baseAlpha, showExtra): (Double, Bool) = switch skyPhase {
                case .fajrToSunrise: (0.85 * (1.0 - p * 0.85), false)
                case .maghribToIsha: (0.15 + 0.65 * p, false)
                case .ishaToLastThird: (0.72, false)
                case .lastThirdToFajr: (0.95, true)
                case .sunriseToAsr, .asrToMaghrib: (0.0, false)
                }
                if baseAlpha > 0.02 {
                    let starColor = Color(hex: 0xFFF6DE)
                    for star in archStars where !star.extra || showExtra {
                        let r = star.r * 0.9
                        let rect = CGRect(x: w * star.x - r, y: h * star.y - r, width: r * 2, height: r * 2)
                        layer.fill(
                            Path(ellipseIn: rect),
                            with: .color(starColor.opacity(min(max(star.alpha * baseAlpha, 0), 1)))
                        )
                    }
                }

                // Sun or Hijri-phase moon
                switch skyPhase {
                case .sunriseToAsr:
                    let angle = Double.pi * (0.14 + 0.72 * p)
                    let cx = w * CGFloat(0.50 - 0.26 * cos(angle))
                    let cy = h * CGFloat(0.52 - 0.29 * sin(angle))
                    let glowR = w * 0.17
                    let sunR = w * 0.105
                    layer.fill(
                        Path(ellipseIn: CGRect(x: cx - glowR, y: cy - glowR, width: glowR * 2, height: glowR * 2)),
                        with: .color(Color(hex: 0xFFF1C7).opacity(0.28))
                    )
                    layer.fill(
                        Path(ellipseIn: CGRect(x: cx - sunR, y: cy - sunR, width: sunR * 2, height: sunR * 2)),
                        with: .color(Color(hex: 0xFFF4D2))
                    )
                case .asrToMaghrib:
                    let cx = w * CGFloat(0.64 + 0.09 * p)
                    let cy = h * CGFloat(0.37 + 0.17 * p)
                    let glowR = w * 0.19
                    let sunR = w * 0.115
                    layer.fill(
                        Path(ellipseIn: CGRect(x: cx - glowR, y: cy - glowR, width: glowR * 2, height: glowR * 2)),
                        with: .color(Color(hex: 0xF6C284).opacity(0.30))
                    )
                    layer.fill(
                        Path(ellipseIn: CGRect(x: cx - sunR, y: cy - sunR, width: sunR * 2, height: sunR * 2)),
                        with: .color(Color(hex: 0xFAD39B))
                    )
                case .ishaToLastThird, .lastThirdToFajr:
                    let cx = w * CGFloat(skyPhase == .ishaToLastThird ? (0.66 - 0.05 * p) : (0.61 - 0.07 * p))
                    let cy = h * CGFloat(skyPhase == .ishaToLastThird ? (0.28 + 0.07 * p) : (0.35 + 0.10 * p))
                    let moonR = w * 0.11
                    let moonColor = Color(hex: 0xF7E9C6)
                    layer.fill(
                        Path(ellipseIn: CGRect(x: cx - moonR, y: cy - moonR, width: moonR * 2, height: moonR * 2)),
                        with: .color(moonColor.opacity(0.14))
                    )
                    let phase = hijriMoonPath(center: CGPoint(x: cx, y: cy), radius: moonR, hijriDay: hijriDay)
                    if !phase.isNew {
                        layer.fill(phase.lit, with: .color(moonColor))
                    }
                case .fajrToSunrise, .maghribToIsha:
                    break
                }

                // Fixed mosque silhouette
                let leftMinaret = Path { path in
                    path.move(to: CGPoint(x: w * 0.14, y: h))
                    path.addLine(to: CGPoint(x: w * 0.14, y: h * 0.71))
                    path.addLine(to: CGPoint(x: w * 0.20, y: h * 0.635))
                    path.addLine(to: CGPoint(x: w * 0.26, y: h * 0.71))
                    path.addLine(to: CGPoint(x: w * 0.26, y: h))
                    path.closeSubpath()
                }
                let rightMinaret = Path { path in
                    path.move(to: CGPoint(x: w * 0.74, y: h))
                    path.addLine(to: CGPoint(x: w * 0.74, y: h * 0.71))
                    path.addLine(to: CGPoint(x: w * 0.80, y: h * 0.635))
                    path.addLine(to: CGPoint(x: w * 0.86, y: h * 0.71))
                    path.addLine(to: CGPoint(x: w * 0.86, y: h))
                    path.closeSubpath()
                }
                layer.fill(leftMinaret, with: .color(minaretColor))
                layer.fill(rightMinaret, with: .color(minaretColor))

                let dome = Path { path in
                    path.move(to: CGPoint(x: w * 0.27, y: h))
                    path.addLine(to: CGPoint(x: w * 0.27, y: h * 0.78))
                    path.addCurve(
                        to: CGPoint(x: w * 0.50, y: h * 0.49),
                        control1: CGPoint(x: w * 0.27, y: h * 0.635),
                        control2: CGPoint(x: w * 0.41, y: h * 0.60)
                    )
                    path.addCurve(
                        to: CGPoint(x: w * 0.73, y: h * 0.78),
                        control1: CGPoint(x: w * 0.59, y: h * 0.60),
                        control2: CGPoint(x: w * 0.73, y: h * 0.635)
                    )
                    path.addLine(to: CGPoint(x: w * 0.73, y: h))
                    path.closeSubpath()
                }
                layer.fill(dome, with: .color(domeColor))

                let door = Path { path in
                    path.move(to: CGPoint(x: w * 0.42, y: h))
                    path.addLine(to: CGPoint(x: w * 0.42, y: h * 0.895))
                    path.addQuadCurve(
                        to: CGPoint(x: w * 0.50, y: h * 0.805),
                        control: CGPoint(x: w * 0.42, y: h * 0.835)
                    )
                    path.addQuadCurve(
                        to: CGPoint(x: w * 0.58, y: h * 0.895),
                        control: CGPoint(x: w * 0.58, y: h * 0.835)
                    )
                    path.addLine(to: CGPoint(x: w * 0.58, y: h))
                    path.closeSubpath()
                }
                layer.fill(door, with: .color(doorwayColor))
            }

            context.stroke(arch, with: .color(borderColor), lineWidth: 1.6)
        }
        .animation(.easeInOut(duration: 0.6), value: skyPhase)
        .accessibilityHidden(true)
    }
}

private struct PrayerAlertSheet: View {
    let store: PrayerStore
    let prayer: PrayerName
    @Environment(\.dismiss) private var dismiss
    @Namespace private var modePillNamespace
    @State private var appliedAll = false

    private let reminderOptions: [Int32] = [0, 10, 15, 30]

    var body: some View {
        let state = store.state
        let config = state.notifications.forPrayer(prayer: prayer)
        let timeText = formatTime(state.snapshot.schedule.timeOf(name: prayer))
        let showAlarmDenied = {
            if #available(iOS 26.0, *) {
                return config.isAlarmActive && store.alarmAuthState == .denied
            }
            return false
        }()

        VStack(alignment: .leading, spacing: 18) {
            HStack(alignment: .center) {
                Text("\(prayer.title), \(timeText)")
                    .font(.system(size: 24, weight: .semibold, design: .serif))
                    .monospacedDigit()
                    .foregroundStyle(Color("PrimaryText"))
                Spacer()
                Button("Done") {
                    dismiss()
                }
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(Color("Accent"))
                .buttonStyle(.plain)
            }

            if store.notificationAuthState == .denied || showAlarmDenied {
                HStack(spacing: 10) {
                    Text(showAlarmDenied
                        ? "Alarm permission is off. Enable it in Settings."
                        : "Notifications are turned off. Enable them in Settings.")
                        .font(.system(size: 12))
                        .foregroundStyle(Color("PrimaryText"))
                    Spacer(minLength: 4)
                    Button("Settings") {
                        store.openNotificationSettings()
                    }
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Color("Accent"))
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(Color("Accent").opacity(0.12), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            }

            // Native capsule pill bar: Adhan · Ringtone · Tone · Silent · Off
            HStack(spacing: 0) {
                ForEach(alertModeOptions, id: \.self) { mode in
                    let selected = config.mode == mode
                    Button {
                        withAnimation(.snappy(duration: 0.22)) {
                            store.setAlertMode(for: prayer, mode: mode)
                        }
                    } label: {
                        Text(mode.title)
                            .font(.system(size: 13, weight: selected ? .semibold : .medium))
                            .foregroundStyle(selected ? Color.white : Color("PrimaryText"))
                            .lineLimit(1)
                            .minimumScaleFactor(0.85)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background {
                                if selected {
                                    Capsule()
                                        .fill(Color("Accent"))
                                        .matchedGeometryEffect(id: "alertModePill", in: modePillNamespace)
                                }
                            }
                            .contentShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(4)
            .background(Color("Background"), in: Capsule())

            // Single grouped native settings card matching mockup
            VStack(spacing: 0) {
                if config.mode == .ringtone {
                    ringtoneRow(config: config)
                    cardDivider
                }

                if #available(iOS 26.0, *) {
                    intrusiveAlarmRow(config: config)
                    cardDivider
                }

                reminderMenuRow(
                    title: "Remind before \(prayer.title)",
                    selectedMinutes: config.remindBeforeMinutes
                ) { minutes in
                    store.setRemindBefore(for: prayer, minutes: minutes)
                }

                if prayer == .fajr {
                    cardDivider
                    reminderMenuRow(
                        title: "Remind before sunrise",
                        selectedMinutes: config.remindBeforeSunriseMinutes
                    ) { minutes in
                        store.setFajrRemindBeforeSunrise(minutes: minutes)
                    }
                }
            }
            .background(Color("Background"), in: RoundedRectangle(cornerRadius: 18, style: .continuous))

            Button {
                store.applyAlertToAll(from: prayer)
                appliedAll = true
                Task {
                    try? await Task.sleep(for: .seconds(2))
                    appliedAll = false
                }
            } label: {
                Text(appliedAll ? "Applied to all prayers" : "Use for all prayers")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(Color("Accent"))
                    .frame(maxWidth: .infinity, minHeight: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Spacer(minLength: 0)
        }
        .padding(.horizontal, 20)
        .padding(.top, 22)
        .padding(.bottom, 16)
        .task {
            await store.refreshNotificationAuth()
        }
    }

    private var cardDivider: some View {
        Rectangle()
            .fill(Color("PrimaryText").opacity(0.08))
            .frame(height: 0.5)
            .padding(.horizontal, 16)
    }

    private func ringtoneRow(config: PrayerAlertConfig) -> some View {
        HStack {
            Text("Ringtone")
                .font(.system(size: 16))
                .foregroundStyle(Color("PrimaryText"))
            Spacer()
            Menu {
                ForEach(PrayerNotificationModelsKt.BUNDLED_RINGTONES, id: \.id) { tone in
                    Button {
                        store.setRingtone(for: prayer, id: tone.id, name: tone.name)
                    } label: {
                        if config.ringtoneId == tone.id {
                            Label(tone.name, systemImage: "checkmark")
                        } else {
                            Text(tone.name)
                        }
                    }
                }
            } label: {
                HStack(spacing: 5) {
                    Text(config.ringtoneName)
                        .font(.system(size: 16, weight: .semibold))
                    Image(systemName: "chevron.down")
                        .font(.system(size: 11, weight: .semibold))
                }
                .foregroundStyle(Color("Accent"))
            }
        }
        .padding(.horizontal, 16)
        .frame(minHeight: 54)
    }

    @available(iOS 26.0, *)
    private func intrusiveAlarmRow(config: PrayerAlertConfig) -> some View {
        let enabled = config.supportsSound
        let binding = Binding<Bool>(
            get: { enabled && config.intrusiveAlarm },
            set: { store.setIntrusiveAlarm(for: prayer, enabled: $0) }
        )
        return HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text("Intrusive alarm")
                    .font(.system(size: 16))
                    .foregroundStyle(Color("PrimaryText"))
                Text("Full screen, rings even on silent")
                    .font(.system(size: 13))
                    .foregroundStyle(Color("SecondaryText"))
            }
            .opacity(enabled ? 1.0 : 0.5)
            Spacer()
            Toggle("Intrusive alarm", isOn: binding)
                .labelsHidden()
                .tint(Color("Accent"))
                .disabled(!enabled)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .frame(minHeight: 62)
    }

    private func reminderMenuRow(
        title: String,
        selectedMinutes: Int32,
        onSelect: @escaping (Int32) -> Void
    ) -> some View {
        let labelText = selectedMinutes == 0 ? "Off" : "\(selectedMinutes) min"
        return HStack {
            Text(title)
                .font(.system(size: 16))
                .foregroundStyle(Color("PrimaryText"))
            Spacer()
            Menu {
                ForEach(reminderOptions, id: \.self) { minutes in
                    let optionTitle = minutes == 0 ? "Off" : "\(minutes) min"
                    Button {
                        onSelect(minutes)
                    } label: {
                        if minutes == selectedMinutes {
                            Label(optionTitle, systemImage: "checkmark")
                        } else {
                            Text(optionTitle)
                        }
                    }
                }
            } label: {
                HStack(spacing: 5) {
                    Text(labelText)
                        .font(.system(size: 16, weight: .semibold))
                        .monospacedDigit()
                    Image(systemName: "chevron.down")
                        .font(.system(size: 11, weight: .semibold))
                }
                .foregroundStyle(Color("Accent"))
            }
        }
        .padding(.horizontal, 16)
        .frame(minHeight: 54)
    }
}

private struct MethodSheet: View {
    let store: PrayerStore

    private let methods: [PrayerMethod] = [
        .karachi, .mwl, .isna, .ummAlQura, .dubai, .egyptian, .jaafri,
    ]
    private let madhabs: [AsrMadhab] = [.hanafi, .shafi]

    var body: some View {
        let settings = store.state.settings
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                title("Calculation method")

                VStack(spacing: 0) {
                    ForEach(Array(methods.enumerated()), id: \.element) { idx, method in
                        option(method.title, selected: method == settings.method) {
                            store.setMethod(method)
                        }
                        if idx < methods.count - 1 {
                            divider
                        }
                    }
                }
                .background(Color("Background"), in: RoundedRectangle(cornerRadius: 18, style: .continuous))

                if settings.method == .jaafri {
                    Text("Ja'fari (Ithna Ashari): 16° Fajr · 4° Maghrib · 14° Isha (Leva Institute, Qom). Asr typically uses Standard.")
                        .font(.system(size: 12))
                        .foregroundStyle(Color("SecondaryText"))
                        .padding(.horizontal, 4)
                }

                title("Asr (madhab)").padding(.top, 4)

                VStack(spacing: 0) {
                    ForEach(Array(madhabs.enumerated()), id: \.element) { idx, madhab in
                        option(madhab.title, subtitle: madhab.subtitle, selected: madhab == settings.madhab) {
                            store.setMadhab(madhab)
                        }
                        if idx < madhabs.count - 1 {
                            divider
                        }
                    }
                }
                .background(Color("Background"), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            }
            .padding(24)
        }
    }

    private var divider: some View {
        Rectangle()
            .fill(Color("PrimaryText").opacity(0.1))
            .frame(height: 0.5)
            .padding(.horizontal, 16)
    }

    private func title(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 20, weight: .medium, design: .serif))
            .foregroundStyle(Color("PrimaryText"))
    }

    private func option(
        _ text: String,
        subtitle: String? = nil,
        selected: Bool,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack {
                VStack(alignment: .leading, spacing: 1) {
                    Text(text)
                        .font(.system(size: 15, weight: selected ? .semibold : .regular))
                    if let subtitle {
                        Text(subtitle)
                            .font(.system(size: 12))
                            .foregroundStyle(Color("SecondaryText"))
                    }
                }
                Spacer()
                if selected {
                    Image(systemName: "checkmark")
                        .font(.system(size: 14, weight: .semibold))
                }
            }
            .foregroundStyle(selected ? Color("Accent") : Color("PrimaryText"))
            .padding(.horizontal, 16)
            .frame(minHeight: 48)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private func shortestAngleDelta(from: Double, to: Double) -> Double {
    (to - from + 540).truncatingRemainder(dividingBy: 360) - 180
}

private struct QiblaSheet: View {
    let store: PrayerStore
    @State private var smoothedRing: Double = 0
    @State private var smoothedNeedle: Double = 0

    var body: some View {
        let bearing = store.state.snapshot.qiblaBearing
        let heading = store.heading
        let relative = heading.map { (bearing - $0 + 540).truncatingRemainder(dividingBy: 360) - 180 }
        let aligned = relative.map { abs($0) <= 3 } ?? false
        let needle: Color = aligned ? Color("Accent") : Color("PrimaryText")
        let ring = Color("SecondaryText").opacity(0.28)
        let dialSize: CGFloat = 244
        let inset: CGFloat = 18

        VStack(spacing: 16) {
            Text("Qibla")
                .font(.system(size: 20, weight: .medium, design: .serif))
                .foregroundStyle(Color("PrimaryText"))

            ZStack {
                // Fixed 12 o'clock alignment pointer
                Canvas { context, size in
                    let cx = size.width / 2
                    let tipY: CGFloat = 12
                    var tri = Path()
                    tri.move(to: CGPoint(x: cx, y: tipY))
                    tri.addLine(to: CGPoint(x: cx - 5, y: tipY - 8))
                    tri.addLine(to: CGPoint(x: cx + 5, y: tipY - 8))
                    tri.closeSubpath()
                    context.fill(
                        tri,
                        with: .color(aligned ? Color("Accent") : Color("SecondaryText").opacity(0.5))
                    )
                }

                // Rotating compass ring (inset so strokes/ticks never clip at any rotation)
                Canvas { context, size in
                    let r = min(size.width, size.height) / 2 - inset
                    let center = CGPoint(x: size.width / 2, y: size.height / 2)
                    context.stroke(
                        Path(ellipseIn: CGRect(x: center.x - r, y: center.y - r, width: r * 2, height: r * 2)),
                        with: .color(ring),
                        lineWidth: 1.5
                    )
                    for i in 0..<12 {
                        let angle = (2 * Double.pi * Double(i) / 12) - Double.pi / 2
                        let inner = i % 3 == 0 ? r - 12 : r - 6
                        let p1 = CGPoint(x: center.x + cos(angle) * inner, y: center.y + sin(angle) * inner)
                        let p2 = CGPoint(x: center.x + cos(angle) * r, y: center.y + sin(angle) * r)
                        var tick = Path()
                        tick.move(to: p1)
                        tick.addLine(to: p2)
                        context.stroke(
                            tick,
                            with: .color(i == 0 ? Color("Accent") : ring),
                            style: StrokeStyle(lineWidth: i % 3 == 0 ? 2.2 : 1.2, lineCap: .round)
                        )
                    }
                }
                .rotationEffect(.degrees(smoothedRing))

                // Single tapered compass needle
                Canvas { context, size in
                    let r = min(size.width, size.height) / 2 - inset
                    let center = CGPoint(x: size.width / 2, y: size.height / 2)
                    let tipY = center.y - r + 18
                    let tailY = center.y + r * 0.36
                    let halfW: CGFloat = 6.5

                    var northHalf = Path()
                    northHalf.move(to: CGPoint(x: center.x, y: tipY))
                    northHalf.addLine(to: CGPoint(x: center.x - halfW, y: center.y))
                    northHalf.addLine(to: CGPoint(x: center.x + halfW, y: center.y))
                    northHalf.closeSubpath()

                    var southHalf = Path()
                    southHalf.move(to: CGPoint(x: center.x, y: tailY))
                    southHalf.addLine(to: CGPoint(x: center.x - halfW * 0.78, y: center.y))
                    southHalf.addLine(to: CGPoint(x: center.x + halfW * 0.78, y: center.y))
                    southHalf.closeSubpath()

                    context.fill(southHalf, with: .color(needle.opacity(0.25)))
                    context.fill(northHalf, with: .color(needle))

                    let pin = CGRect(x: center.x - 4.5, y: center.y - 4.5, width: 9, height: 9)
                    context.fill(Path(ellipseIn: pin), with: .color(Color("Background")))
                    context.stroke(Path(ellipseIn: pin), with: .color(needle), lineWidth: 2)
                }
                .rotationEffect(.degrees(smoothedNeedle))
            }
            .frame(width: dialSize, height: dialSize)

            Text("\(Int(bearing.rounded()))°")
                .font(.system(size: 36, weight: .medium, design: .serif))
                .monospacedDigit()
                .foregroundStyle(aligned ? Color("Accent") : Color("PrimaryText"))

            Text(
                heading == nil
                    ? "Waiting for compass — needle shows bearing from north"
                    : aligned ? "Aligned with the Qibla" : "Turn until the needle points up"
            )
            .font(.system(size: 14))
            .foregroundStyle(aligned ? Color("Accent") : Color("SecondaryText"))
            .padding(.horizontal, aligned ? 14 : 0)
            .padding(.vertical, aligned ? 6 : 0)
            .background(aligned ? Color("Accent").opacity(0.14) : .clear, in: Capsule())
        }
        .padding(.top, 24)
        .padding(.horizontal, 24)
        .frame(maxWidth: .infinity)
        .onAppear {
            smoothedNeedle = bearing
            smoothedRing = 0
            store.startHeading()
        }
        .onDisappear { store.stopHeading() }
        .onChange(of: heading) { _, newHeading in
            let targetRing = newHeading.map { -$0 } ?? 0
            let targetNeedle = newHeading.map { (bearing - $0 + 540).truncatingRemainder(dividingBy: 360) - 180 } ?? bearing
            withAnimation(.easeOut(duration: 0.14)) {
                smoothedRing += shortestAngleDelta(from: smoothedRing, to: targetRing)
                smoothedNeedle += shortestAngleDelta(from: smoothedNeedle, to: targetNeedle)
            }
        }
    }
}
