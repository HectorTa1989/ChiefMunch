// Theme.swift
// ChiefMunch

import SwiftUI
import UIKit

// MARK: - App Theme Color

enum AppThemeColor: String, CaseIterable, Identifiable {
    // ChiefMunch default: warm amber-orange (replaces FudAI pink)
    case chiefOrange
    case red
    case amber
    case green
    case mint
    case teal
    case blue
    case purple

    static let storageKey    = "appThemeColor"
    static let defaultColor: AppThemeColor = .chiefOrange

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .chiefOrange: return "Chief Orange"
        case .red:         return "Red"
        case .amber:       return "Amber"
        case .green:       return "Green"
        case .mint:        return "Mint"
        case .teal:        return "Teal"
        case .blue:        return "Blue"
        case .purple:      return "Purple"
        }
    }

    var color: Color { Color(hex: startHex) }

    var gradientColors: [Color] { [Color(hex: startHex), Color(hex: endHex)] }

    /// Alternate icon asset name registered in Assets.xcassets
    var alternateIconName: String? {
        switch self {
        case .chiefOrange: return nil              // default icon
        case .red:         return "AppIconRed"
        case .amber:       return "AppIconAmber"
        case .green:       return "AppIconGreen"
        case .mint:        return "AppIconMint"
        case .teal:        return "AppIconTeal"
        case .blue:        return "AppIconBlue"
        case .purple:      return "AppIconPurple"
        }
    }

    static var current: AppThemeColor {
        guard let raw  = UserDefaults.standard.string(forKey: storageKey),
              let theme = AppThemeColor(rawValue: raw) else { return defaultColor }
        return theme
    }

    static func color(for rawValue: String) -> AppThemeColor {
        AppThemeColor(rawValue: rawValue) ?? defaultColor
    }

    @MainActor
    static func applyAppIconIfNeeded(for themeColor: AppThemeColor) {
        let application = UIApplication.shared
        guard application.supportsAlternateIcons,
              application.alternateIconName != themeColor.alternateIconName else { return }
        if let name = themeColor.alternateIconName {
            // Alternate icon sets aren't shipped yet; asking iOS for a missing
            // one fails, so skip rather than attempt it on every launch.
            let icons = Bundle.main.object(forInfoDictionaryKey: "CFBundleIcons") as? [String: Any]
            let alternates = icons?["CFBundleAlternateIcons"] as? [String: Any] ?? [:]
            guard alternates[name] != nil else { return }
        }
        application.setAlternateIconName(themeColor.alternateIconName)
    }

    // MARK: - Hex palette

    private var startHex: UInt {
        switch self {
        case .chiefOrange: return 0xFF6B00
        case .red:         return 0xFF3B30
        case .amber:       return 0xFFB300
        case .green:       return 0x34C759
        case .mint:        return 0x00C7BE
        case .teal:        return 0x30B0C7
        case .blue:        return 0x0A84FF
        case .purple:      return 0xAF52DE
        }
    }

    private var endHex: UInt {
        switch self {
        case .chiefOrange: return 0xFF9A3C
        case .red:         return 0xFF6961
        case .amber:       return 0xFFD54F
        case .green:       return 0x62D46F
        case .mint:        return 0x66D4CF
        case .teal:        return 0x64D2FF
        case .blue:        return 0x5EAEFF
        case .purple:      return 0xBF5AF2
        }
    }
}

// MARK: - App Colors

enum AppColors {
    // Semantic colour aliases — all driven by AppThemeColor.current
    static var calorieGradient: [Color] { AppThemeColor.current.gradientColors }
    static var calorie: Color           { AppThemeColor.current.color }
    static var proteinGradient: [Color] { calorieGradient }
    static var protein: Color           { calorie }
    static var carbsGradient: [Color]   { calorieGradient }
    static var carbs: Color             { calorie }
    static var fatGradient: [Color]     { calorieGradient }
    static var fat: Color               { calorie }

    // Background / card — asset-catalogue driven for light/dark support
    static let appBackground = Color("appBackground")
    static let appCard       = Color("appCard")
}

// MARK: - Color(hex:)

extension Color {
    init(hex: UInt, opacity: Double = 1.0) {
        self.init(
            red:     Double((hex >> 16) & 0xFF) / 255,
            green:   Double((hex >> 8)  & 0xFF) / 255,
            blue:    Double( hex        & 0xFF) / 255,
            opacity: opacity
        )
    }
}

// MARK: - Global Dynamic Colors
// Replaces static private lets inside individual views.

var cyanAccent: Color {
    let raw = UserDefaults.standard.string(forKey: AppThemeColor.storageKey) ?? AppThemeColor.defaultColor.rawValue
    let theme = AppThemeColor(rawValue: raw) ?? .chiefOrange
    return theme.gradientColors.first ?? .orange
}

var cyanGlow: Color {
    let raw = UserDefaults.standard.string(forKey: AppThemeColor.storageKey) ?? AppThemeColor.defaultColor.rawValue
    let theme = AppThemeColor(rawValue: raw) ?? .chiefOrange
    return theme.gradientColors.last ?? .orange
}

var bgBase: Color {
    let isDark = (UserDefaults.standard.string(forKey: "appearanceMode") ?? "dark") == "dark"
    return isDark ? Color(hex: 0x09090B) : Color(hex: 0xF4F4F5)
}

var bgSurface: Color {
    let isDark = (UserDefaults.standard.string(forKey: "appearanceMode") ?? "dark") == "dark"
    return isDark ? Color(hex: 0x0C0C0F) : Color(hex: 0xFFFFFFFF)
}

var bgSurface2: Color {
    let isDark = (UserDefaults.standard.string(forKey: "appearanceMode") ?? "dark") == "dark"
    return isDark ? Color(hex: 0x141418) : Color(hex: 0xE4E4E7)
}

var bgSurface3: Color {
    let isDark = (UserDefaults.standard.string(forKey: "appearanceMode") ?? "dark") == "dark"
    return isDark ? Color(hex: 0x1A1A1F) : Color(hex: 0xD4D4D8)
}

var bgOverlay: Color {
    let isDark = (UserDefaults.standard.string(forKey: "appearanceMode") ?? "dark") == "dark"
    return isDark ? Color(hex: 0x27272A) : Color(hex: 0xD4D4D8)
}

var textPrimary: Color {
    let isDark = (UserDefaults.standard.string(forKey: "appearanceMode") ?? "dark") == "dark"
    return isDark ? Color(hex: 0xFAFAFA) : Color(hex: 0x09090B)
}

var textSecondary: Color {
    let isDark = (UserDefaults.standard.string(forKey: "appearanceMode") ?? "dark") == "dark"
    return isDark ? Color(hex: 0xA1A1AA) : Color(hex: 0x71717A)
}

var textMuted: Color {
    let isDark = (UserDefaults.standard.string(forKey: "appearanceMode") ?? "dark") == "dark"
    return isDark ? Color(hex: 0x52525B) : Color(hex: 0xA1A1AA)
}
