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
    @Environment(\.colorScheme) private var colorScheme
    @State private var showMethod = false
    @State private var showQibla = false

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
        let topColor = Color("Accent").opacity(isDark ? 0.17 : 0.13)
        let bottomTint: Color = switch snap.nextPrayer {
        case .maghrib:
            (isDark ? Color(hex: 0xD97E52) : Color(hex: 0xC47D4E)).opacity(isDark ? 0.10 : 0.08)
        case .dhuhr, .asr:
            (isDark ? Color(hex: 0xE3B34C) : Color(hex: 0xCFA862)).opacity(isDark ? 0.06 : 0.06)
        default:
            Color.clear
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

                PrayerArchIllustration(nextPrayer: snap.nextPrayer, isDark: isDark)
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
        let sunriseTime = formatTime(snap.schedule.timeOf(name: .sunrise))
        let lastThirdTime = formatTime(snap.schedule.lastThirdOfNightEpochMillis)

        return VStack(spacing: 2) {
            ForEach(obligatoryPrayers, id: \.self) { name in
                let millis = snap.schedule.timeOf(name: name)
                let isNext = name == snap.nextPrayer && !snap.isNextPrayerTomorrow
                let isCurrent = name == snap.currentPrayer
                let isPast = millis < snap.nowEpochMillis && !isCurrent && !isNext
                let subtitle: String? = switch name {
                case .fajr: "Ends at sunrise, \(sunriseTime)"
                case .isha: "Last third at \(lastThirdTime)"
                default: nil
                }

                prayerRow(
                    name: name,
                    timeText: formatTime(millis),
                    subtitle: subtitle,
                    highlighted: isNext,
                    active: isCurrent,
                    past: isPast
                )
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
        highlighted: Bool,
        active: Bool,
        past: Bool
    ) -> some View {
        HStack(spacing: 12) {
            Image(systemName: name.rowSymbol)
                .font(.system(size: 17, weight: .medium))
                .foregroundStyle(name.iconColor(dark: isDark))
                .frame(width: 24, alignment: .center)

            VStack(alignment: .leading, spacing: 1) {
                HStack(spacing: 7) {
                    Text(name.title)
                        .font(.system(size: 17, weight: (highlighted || active) ? .semibold : .medium))
                        .foregroundStyle(Color("PrimaryText"))
                    if active {
                        Circle()
                            .fill(Color("Accent"))
                            .frame(width: 6, height: 6)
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
                .font(.system(size: 17, weight: (highlighted || active) ? .semibold : .regular))
                .monospacedDigit()
                .foregroundStyle((highlighted || active) ? Color("Accent") : Color("PrimaryText"))
        }
        .padding(.horizontal, 12)
        .padding(.vertical, subtitle != nil ? 10 : 13)
        .background(
            highlighted ? Color("Accent").opacity(isDark ? 0.18 : 0.13) : .clear,
            in: RoundedRectangle(cornerRadius: 14, style: .continuous)
        )
        .opacity(past ? 0.68 : 1.0)
    }
}

private struct PrayerArchIllustration: View {
    let nextPrayer: PrayerName
    let isDark: Bool

    var body: some View {
        Canvas { context, size in
            let w = size.width
            let h = size.height

            let arch = Path { p in
                p.move(to: CGPoint(x: w * 0.06, y: h))
                p.addLine(to: CGPoint(x: w * 0.06, y: h * 0.39))
                p.addCurve(
                    to: CGPoint(x: w * 0.50, y: h * 0.04),
                    control1: CGPoint(x: w * 0.06, y: h * 0.20),
                    control2: CGPoint(x: w * 0.36, y: h * 0.14)
                )
                p.addCurve(
                    to: CGPoint(x: w * 0.94, y: h * 0.39),
                    control1: CGPoint(x: w * 0.64, y: h * 0.14),
                    control2: CGPoint(x: w * 0.94, y: h * 0.20)
                )
                p.addLine(to: CGPoint(x: w * 0.94, y: h))
                p.closeSubpath()
            }

            let skyTop: Color = switch nextPrayer {
            case .maghrib: isDark ? Color(hex: 0x4A3528) : Color(hex: 0x6B7F73)
            case .dhuhr, .asr: isDark ? Color(hex: 0x28473A) : Color(hex: 0x5D8776)
            default: isDark ? Color(hex: 0x1F3B30) : Color(hex: 0x4F7A6A)
            }
            let skyBottom: Color = switch nextPrayer {
            case .maghrib: isDark ? Color(hex: 0x6A4834) : Color(hex: 0xE7C29B)
            case .dhuhr, .asr: isDark ? Color(hex: 0x3E3B2B) : Color(hex: 0xECDBBB)
            default: isDark ? Color(hex: 0x2E3830) : Color(hex: 0xE3D3B8)
            }
            let borderColor = isDark
                ? Color(hex: 0xA28C63).opacity(0.55)
                : Color(hex: 0xC2A26E).opacity(0.85)
            let domeColor = isDark ? Color(hex: 0x3B7E61) : Color(hex: 0x2B634A)
            let minaretColor = isDark ? Color(hex: 0x2B5F49) : Color(hex: 0x3F765D)
            let celestialColor = isDark ? Color(hex: 0xF0DFB8) : Color(hex: 0xFBF0D5)
            let doorwayColor = isDark ? Color(hex: 0x1C1B19) : Color(hex: 0xEFE4D2)

            context.drawLayer { layer in
                layer.clip(to: arch)
                layer.fill(
                    Path(CGRect(origin: .zero, size: size)),
                    with: .linearGradient(
                        Gradient(colors: [skyTop, skyBottom]),
                        startPoint: CGPoint(x: w / 2, y: 0),
                        endPoint: CGPoint(x: w / 2, y: h)
                    )
                )

                switch nextPrayer {
                case .dhuhr, .asr:
                    let r = w * 0.11
                    layer.fill(
                        Path(ellipseIn: CGRect(x: w * 0.69 - r, y: h * 0.28 - r, width: r * 2, height: r * 2)),
                        with: .color(celestialColor.opacity(0.9))
                    )
                case .maghrib:
                    let r = w * 0.13
                    layer.fill(
                        Path(ellipseIn: CGRect(x: w * 0.70 - r, y: h * 0.54 - r, width: r * 2, height: r * 2)),
                        with: .color(Color(hex: 0xF3BA86).opacity(0.88))
                    )
                default:
                    layer.drawLayer { moonLayer in
                        let cx = w * 0.68
                        let cy = h * 0.29
                        let r = w * 0.115
                        moonLayer.fill(
                            Path(ellipseIn: CGRect(x: cx - r, y: cy - r, width: r * 2, height: r * 2)),
                            with: .color(celestialColor)
                        )
                        moonLayer.blendMode = .destinationOut
                        moonLayer.fill(
                            Path(ellipseIn: CGRect(x: cx - r * 0.45, y: cy - r * 1.15, width: r * 1.8, height: r * 1.8)),
                            with: .color(.black)
                        )
                    }
                }

                let leftMinaret = Path { p in
                    p.move(to: CGPoint(x: w * 0.14, y: h))
                    p.addLine(to: CGPoint(x: w * 0.14, y: h * 0.71))
                    p.addLine(to: CGPoint(x: w * 0.20, y: h * 0.635))
                    p.addLine(to: CGPoint(x: w * 0.26, y: h * 0.71))
                    p.addLine(to: CGPoint(x: w * 0.26, y: h))
                    p.closeSubpath()
                }
                let rightMinaret = Path { p in
                    p.move(to: CGPoint(x: w * 0.74, y: h))
                    p.addLine(to: CGPoint(x: w * 0.74, y: h * 0.71))
                    p.addLine(to: CGPoint(x: w * 0.80, y: h * 0.635))
                    p.addLine(to: CGPoint(x: w * 0.86, y: h * 0.71))
                    p.addLine(to: CGPoint(x: w * 0.86, y: h))
                    p.closeSubpath()
                }
                layer.fill(leftMinaret, with: .color(minaretColor))
                layer.fill(rightMinaret, with: .color(minaretColor))

                let dome = Path { p in
                    p.move(to: CGPoint(x: w * 0.27, y: h))
                    p.addLine(to: CGPoint(x: w * 0.27, y: h * 0.78))
                    p.addCurve(
                        to: CGPoint(x: w * 0.50, y: h * 0.49),
                        control1: CGPoint(x: w * 0.27, y: h * 0.635),
                        control2: CGPoint(x: w * 0.41, y: h * 0.60)
                    )
                    p.addCurve(
                        to: CGPoint(x: w * 0.73, y: h * 0.78),
                        control1: CGPoint(x: w * 0.59, y: h * 0.60),
                        control2: CGPoint(x: w * 0.73, y: h * 0.635)
                    )
                    p.addLine(to: CGPoint(x: w * 0.73, y: h))
                    p.closeSubpath()
                }
                layer.fill(dome, with: .color(domeColor))

                let door = Path { p in
                    p.move(to: CGPoint(x: w * 0.42, y: h))
                    p.addLine(to: CGPoint(x: w * 0.42, y: h * 0.895))
                    p.addQuadCurve(
                        to: CGPoint(x: w * 0.50, y: h * 0.805),
                        control: CGPoint(x: w * 0.42, y: h * 0.835)
                    )
                    p.addQuadCurve(
                        to: CGPoint(x: w * 0.58, y: h * 0.895),
                        control: CGPoint(x: w * 0.58, y: h * 0.835)
                    )
                    p.addLine(to: CGPoint(x: w * 0.58, y: h))
                    p.closeSubpath()
                }
                layer.fill(door, with: .color(doorwayColor))
            }

            context.stroke(arch, with: .color(borderColor), lineWidth: 1.6)
        }
        .accessibilityHidden(true)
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
                    Text("Jaafri (Twelver): 16° Fajr · 4° Maghrib · 14° Isha (Leva Institute, Qom). Asr typically uses Shafi'i.")
                        .font(.system(size: 12))
                        .foregroundStyle(Color("SecondaryText"))
                        .padding(.horizontal, 4)
                }

                title("Asr (madhab)").padding(.top, 4)

                VStack(spacing: 0) {
                    ForEach(Array(madhabs.enumerated()), id: \.element) { idx, madhab in
                        option(madhab.title, selected: madhab == settings.madhab) {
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

    private func option(_ text: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack {
                Text(text)
                    .font(.system(size: 15, weight: selected ? .semibold : .regular))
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

private struct QiblaSheet: View {
    let store: PrayerStore

    var body: some View {
        let bearing = store.state.snapshot.qiblaBearing
        let heading = store.heading
        let relative = heading.map { (bearing - $0 + 540).truncatingRemainder(dividingBy: 360) - 180 }
        let aligned = relative.map { abs($0) <= 3 } ?? false
        let needle: Color = aligned ? Color("Accent") : Color("PrimaryText")
        let ring = Color("SecondaryText").opacity(0.28)

        VStack(spacing: 16) {
            Text("Qibla")
                .font(.system(size: 20, weight: .medium, design: .serif))
                .foregroundStyle(Color("PrimaryText"))

            ZStack {
                Canvas { context, size in
                    let r = min(size.width, size.height) / 2
                    let center = CGPoint(x: size.width / 2, y: size.height / 2)
                    context.stroke(
                        Path(ellipseIn: CGRect(x: center.x - r, y: center.y - r, width: r * 2, height: r * 2)),
                        with: .color(ring),
                        lineWidth: 1.5
                    )
                    for i in 0..<12 {
                        let angle = (2 * Double.pi * Double(i) / 12) - Double.pi / 2
                        let inner = i % 3 == 0 ? r * 0.86 : r * 0.92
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
                .rotationEffect(.degrees(heading.map { -$0 } ?? 0))
                .animation(.easeOut(duration: 0.15), value: heading)

                ZStack {
                    Capsule().fill(needle.opacity(0.35)).frame(width: 3, height: 36).offset(y: 18)
                    Capsule().fill(needle).frame(width: 4.5, height: 86).offset(y: -43)
                    Circle().fill(needle).frame(width: 14, height: 14).offset(y: -86)
                    Circle().fill(Color("Background")).frame(width: 10, height: 10)
                    Circle().stroke(needle, lineWidth: 2).frame(width: 10, height: 10)
                }
                .rotationEffect(.degrees(relative ?? bearing))
                .animation(.easeOut(duration: 0.15), value: relative)
            }
            .frame(width: 220, height: 220)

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
        .onAppear { store.startHeading() }
        .onDisappear { store.stopHeading() }
    }
}
