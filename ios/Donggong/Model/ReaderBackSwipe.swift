import Foundation

/// A deliberate rightward swipe may close the reader only when it starts on the left.
enum ReaderBackSwipe {
    static func canStart(startX: CGFloat, width: CGFloat, translation: CGSize) -> Bool {
        width > 0 && startX >= 0 && startX <= width * 0.3
            && translation.width > 0
            && translation.width > abs(translation.height) * 1.5
    }

    static func shouldDismiss(startX: CGFloat, width: CGFloat, translation: CGSize) -> Bool {
        canStart(startX: startX, width: width, translation: translation)
            && translation.width >= 80
    }
}
