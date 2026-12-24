import Foundation
import Shared
import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

// MARK: - App Group & Widget Constants

enum WirdAppGroup {
    static let suiteName = "group.app.wird.shared"
    static let nextPrayerWidgetKind = "WirdNextPrayerWidget"
    static let readQuranWidgetKind = "WirdReadQuranWidget"

    static var defaults: UserDefaults {
        UserDefaults(suiteName: suiteName) ?? .standard
    }

    static var prayerURL: URL {
        URL(string: "wird://prayer")!
    }

    static func quranURL(surahId: Int, ayahNumber: Int) -> URL {
        URL(string: "wird://quran?surah=\(surahId)&ayah=\(ayahNumber)")!
    }
}

// MARK: - Design Tokens & Typography

enum WirdTheme {
    static let uthmaniFontName = "KFGQPCHAFSUthmanicScript-Regula"
    static let indopakFontName = "AlQuran-IndoPak-by-QuranWBW"

    static let background = dynamicColor(light: 0xFAF6EE, dark: 0x121211)
    static let card = dynamicColor(light: 0xF2ECE1, dark: 0x1C1B19)
    static let primaryText = dynamicColor(light: 0x1C1B18, dark: 0xECE8DF)
    static let secondaryText = dynamicColor(light: 0x6E6A61, dark: 0x9A958C)
    static let accent = dynamicColor(light: 0x2D6A4F, dark: 0x52B788)

    static func quranFont(scriptRaw: String, size: CGFloat) -> Font {
        let name = scriptRaw == "indopak" ? indopakFontName : uthmaniFontName
        return .custom(name, size: size)
    }

    static func dynamicColor(light: UInt32, dark: UInt32) -> Color {
        #if canImport(UIKit)
        Color(
            UIColor { traits in
                let hex = traits.userInterfaceStyle == .dark ? dark : light
                return UIColor(
                    red: CGFloat((hex >> 16) & 0xFF) / 255.0,
                    green: CGFloat((hex >> 8) & 0xFF) / 255.0,
                    blue: CGFloat(hex & 0xFF) / 255.0,
                    alpha: 1.0
                )
            }
        )
        #else
        Color(hex: light)
        #endif
    }
}

extension Color {
    init(hex: UInt32) {
        self.init(
            red: Double((hex >> 16) & 0xFF) / 255.0,
            green: Double((hex >> 8) & 0xFF) / 255.0,
            blue: Double(hex & 0xFF) / 255.0
        )
    }
}

// MARK: - Prayer Settings Shared with Widgets

struct WidgetPrayerSettings: Codable, Equatable, Sendable {
    var latitude: Double
    var longitude: Double
    var cityName: String
    var methodName: String
    var madhabName: String

    private static let key = "widget.prayerSettings"

    static let fallback = WidgetPrayerSettings(
        latitude: PrayerSettingsRepository.companion.DEFAULT_LATITUDE,
        longitude: PrayerSettingsRepository.companion.DEFAULT_LONGITUDE,
        cityName: PrayerSettingsRepository.companion.DEFAULT_CITY,
        methodName: PrayerMethod.karachi.name,
        madhabName: AsrMadhab.hanafi.name
    )

    var method: PrayerMethod {
        switch methodName {
        case PrayerMethod.mwl.name: .mwl
        case PrayerMethod.isna.name: .isna
        case PrayerMethod.ummAlQura.name: .ummAlQura
        case PrayerMethod.dubai.name: .dubai
        case PrayerMethod.egyptian.name: .egyptian
        case PrayerMethod.jaafri.name: .jaafri
        default: .karachi
        }
    }

    var madhab: AsrMadhab {
        madhabName == AsrMadhab.shafi.name ? .shafi : .hanafi
    }

    static func load() -> WidgetPrayerSettings {
        guard let data = WirdAppGroup.defaults.data(forKey: key),
              let decoded = try? JSONDecoder().decode(WidgetPrayerSettings.self, from: data)
        else {
            return fallback
        }
        return decoded
    }

    func save() {
        guard let data = try? JSONEncoder().encode(self) else { return }
        WirdAppGroup.defaults.set(data, forKey: Self.key)
    }
}

extension PrayerName {
    var widgetTitle: String {
        switch self {
        case .fajr: "Fajr"
        case .sunrise: "Sunrise"
        case .dhuhr: "Dhuhr"
        case .asr: "Asr"
        case .maghrib: "Maghrib"
        case .isha: "Isha"
        }
    }

    var widgetShortTitle: String {
        switch self {
        case .fajr: "FJR"
        case .sunrise: "SR"
        case .dhuhr: "DHR"
        case .asr: "ASR"
        case .maghrib: "MGB"
        case .isha: "ISH"
        }
    }

    var widgetSymbol: String {
        switch self {
        case .fajr: "moon.stars.fill"
        case .sunrise: "sunrise.fill"
        case .dhuhr: "sun.max.fill"
        case .asr: "sun.haze.fill"
        case .maghrib: "sunset.fill"
        case .isha: "moon.fill"
        }
    }
}

// MARK: - Quran Last-Read Shared with Widgets

struct WidgetQuranSnapshot: Codable, Equatable, Sendable {
    var surahId: Int
    var surahName: String
    var surahNameArabic: String
    var ayahNumber: Int
    var ayahCount: Int
    var juz: Int
    var scriptRaw: String
    var previewTranslation: String

    private static let key = "widget.quranSnapshot"

    static let fallback = WidgetQuranSnapshot(
        surahId: 1,
        surahName: "Al-Fatihah",
        surahNameArabic: "الفاتحة",
        ayahNumber: 1,
        ayahCount: 7,
        juz: 1,
        scriptRaw: "uthmani",
        previewTranslation: "In the name of Allah, the Entirely Merciful, the Especially Merciful."
    )

    var progress: Double {
        guard ayahCount > 0 else { return 0 }
        return min(max(Double(ayahNumber) / Double(ayahCount), 0), 1)
    }

    static func load() -> WidgetQuranSnapshot {
        guard let data = WirdAppGroup.defaults.data(forKey: key),
              let decoded = try? JSONDecoder().decode(WidgetQuranSnapshot.self, from: data)
        else {
            return fallback
        }
        return decoded
    }

    func save() {
        guard let data = try? JSONEncoder().encode(self) else { return }
        WirdAppGroup.defaults.set(data, forKey: Self.key)
    }
}
