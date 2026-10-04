import Foundation
@main struct Checks {
 static func main() {
  func swipe(_ x: CGFloat, _ dx: CGFloat, _ dy: CGFloat) -> Bool {
   ReaderBackSwipe.shouldDismiss(startX: x, width: 400, translation: CGSize(width: dx, height: dy))
  }
  precondition(swipe(0, 100, 5))
  precondition(swipe(120, 100, 5))
  precondition(!swipe(121, 150, 5))
  precondition(!swipe(350, 200, 0))
  precondition(!swipe(40, 10, 200))
  precondition(!swipe(40, -100, 0))
  precondition(!swipe(40, 40, 0))
  precondition(!swipe(40, 100, 100))
  precondition(ReaderBackSwipe.canStart(startX: 40, width: 400, translation: CGSize(width: 25, height: 2)))
  precondition(!ReaderBackSwipe.canStart(startX: 200, width: 400, translation: CGSize(width: 25, height: 2)))
  precondition(!ReaderBackSwipe.canStart(startX: 40, width: 400, translation: CGSize(width: 2, height: 25)))
  print("PASS: left 30% boundary, right-side exclusion, vertical/left/short/diagonal swipe rejection")
 }
}
