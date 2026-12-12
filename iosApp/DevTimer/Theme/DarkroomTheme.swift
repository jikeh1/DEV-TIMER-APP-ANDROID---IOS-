import SwiftUI

struct DarkroomPalette {
    let background: Color
    let surface: Color
    let surfaceVariant: Color
    let primary: Color
    let onPrimary: Color
    let secondary: Color
    let tertiary: Color
    let textPrimary: Color
    let textSecondary: Color
    let outline: Color
    let danger: Color

    static let standard = DarkroomPalette(
        background: Color(hex: 0x121214),
        surface: Color(hex: 0x1E1E24),
        surfaceVariant: Color(hex: 0x282832),
        primary: Color(hex: 0x90CAF9),
        onPrimary: Color(hex: 0x0D47A1),
        secondary: Color(hex: 0x80CBC4),
        tertiary: Color(hex: 0xFFB74D),
        textPrimary: Color(hex: 0xF5F5F7),
        textSecondary: Color(hex: 0xC4C4CC),
        outline: Color(hex: 0x454552),
        danger: Color(hex: 0xEF5350)
    )

    static let safelight = DarkroomPalette(
        background: Color(hex: 0x000000),
        surface: Color(hex: 0x160404),
        surfaceVariant: Color(hex: 0x240707),
        primary: Color(hex: 0xFF453A),
        onPrimary: Color(hex: 0x000000),
        secondary: Color(hex: 0xFF6961),
        tertiary: Color(hex: 0xFF6961),
        textPrimary: Color(hex: 0xFF6961),
        textSecondary: Color(hex: 0xC84B45),
        outline: Color(hex: 0x4E1414),
        danger: Color(hex: 0xFF453A)
    )

    static func current(safelight: Bool) -> DarkroomPalette {
        safelight ? .safelight : .standard
    }
}

extension Color {
    init(hex: UInt32) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b)
    }
}

struct DarkroomCard<Content: View>: View {
    let palette: DarkroomPalette
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            content
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .background(palette.surface)
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .stroke(palette.outline.opacity(0.45), lineWidth: 1)
        )
    }
}
