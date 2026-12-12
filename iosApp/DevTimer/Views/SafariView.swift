import SafariServices
import SwiftUI

struct SheetURL: Identifiable {
    let id = UUID()
    let url: URL

    init?(_ raw: String) {
        let normalized = (raw.hasPrefix("http://") || raw.hasPrefix("https://")) ? raw : "https://\(raw)"
        guard let parsed = URL(string: normalized) else { return nil }
        self.url = parsed
    }
}

struct SafariView: UIViewControllerRepresentable {
    let url: URL

    func makeUIViewController(context: Context) -> SFSafariViewController {
        let controller = SFSafariViewController(url: url)
        controller.preferredBarTintColor = UIColor(red: 0x12 / 255.0, green: 0x12 / 255.0, blue: 0x14 / 255.0, alpha: 1)
        controller.preferredControlTintColor = UIColor(red: 0x90 / 255.0, green: 0xCA / 255.0, blue: 0xF9 / 255.0, alpha: 1)
        return controller
    }

    func updateUIViewController(_ uiViewController: SFSafariViewController, context: Context) {}
}
