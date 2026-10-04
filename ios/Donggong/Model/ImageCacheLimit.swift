import Foundation

enum ImageCacheLimit: String, CaseIterable, Sendable {
    case half = "512", one = "1024", two = "2048", four = "4096", eight = "8192"

    static let key = "imageCacheLimit"
    static let fallback = ImageCacheLimit.one

    static var stored: Self {
        UserDefaults.standard.string(forKey: key).flatMap(Self.init(rawValue:)) ?? fallback
    }

    var bytes: Int { (Int(rawValue) ?? 1024) * 1024 * 1024 }
    var label: String { self == .half ? "512 MB" : "\((Int(rawValue) ?? 1024) / 1024) GB" }
}
