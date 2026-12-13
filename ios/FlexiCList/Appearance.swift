import SwiftUI

/// Defaults from Android res/values/colors.xml, shared by views and Settings.
enum OriginalAppearance {
    static let listBackground = "#008080"
    static let uncheckedColor = "#FF4040"
    static let passedColor = "#40FF40"
    static let itemBackground = "#404080"
    static let descriptionColor = "#00FFFF"
    static let actionColor = "#FFFF00"

    static let toolbar = color(0x3F51B5)
    static let title = color(0xFFFF00)
    static let progressTrack = color(0x102340)
    static let navigationBackground = color(0xD04040)
    static let navigationText = color(0xD0D040)
    static let passedBorder = color(0x18723F)
    static let uncheckedBorder = color(0xE6A93D)
    static let editorTitle = color(0x404040)
    static let editorSave = color(0x80D080)
    static let editorCancel = color(0xD08080)

    static func color(_ rgb: UInt32) -> Color {
        Color(red: Double((rgb >> 16) & 255) / 255,
              green: Double((rgb >> 8) & 255) / 255, blue: Double(rgb & 255) / 255)
    }

    static func migrateDefaults() {
        let defaults = UserDefaults.standard
        guard !defaults.bool(forKey: "originalPaletteApplied") else { return }
        let replacements = [
            "listBackground": ("system", listBackground),
            "uncheckedColor": ("blue", uncheckedColor),
            "passedColor": ("green", passedColor),
            "itemBackground": ("system", itemBackground),
            "descriptionColor": ("system", descriptionColor),
            "actionColor": ("blue", actionColor)
        ]
        for (key, replacement) in replacements {
            // Custom colors use hex values. Keep them when upgrading the first port.
            if defaults.string(forKey: key) == replacement.0 {
                defaults.set(replacement.1, forKey: key)
            }
        }
        defaults.set(true, forKey: "originalPaletteApplied")
    }
}
