import Foundation
enum GalleryLanguage { case korean; @MainActor static var stored = Self.korean; var rawValue: String { "korean" } }
enum ListingMode { case scroll, pagination; @MainActor static var stored = Self.scroll }
struct Gallery { let id: Int64 }
extension Array where Element == Gallery { func uniquedByID() -> Self { self } }
enum TagInfo { static func normalizeQuery(_ s: String) -> String { s } }
@MainActor final class LibraryStore { func recentSearches() -> [String] { [] }; func addRecentSearch(_ s: String) throws {}; func removeRecentSearch(_ s: String) throws {}; func clearRecentSearches() throws {} }
struct ResultPage { let totalCount: Int; let galleries: [Gallery] }
@MainActor enum CoreBridge {
 static var pages: [Int] = []
 static var cancelNext = false
 static func list(page: Int, language: String) async throws -> ResultPage { if cancelNext { cancelNext = false; throw CancellationError() }; pages.append(page); return ResultPage(totalCount: 26, galleries: [Gallery(id: Int64(page))]) }
 static func search(query: String, page: Int, defaultLanguage: String) async throws -> ResultPage { try await list(page: page, language: defaultLanguage) }
}
@main struct Verify {
 @MainActor static func main() async {
  let model = HomeModel(library: LibraryStore())
  await model.ensureLoaded()
  precondition(model.canLoadMore)
  model.loadMore()
  await Task.yield()
  try? await Task.sleep(for: .milliseconds(20))
  precondition(model.page == 2 && !model.canLoadMore, "End of list must use fetched pages, not metadata count")
  ListingMode.stored = .pagination
  await model.ensureLoaded()
  precondition(model.page == 1 && model.galleries.count == 1, "Mode changes must reload page one")
  await model.ensureLoaded()
  precondition(CoreBridge.pages == [1, 2, 1], "Unchanged mode must retain the loaded list")
  ListingMode.stored = .scroll
  await model.ensureLoaded()
  precondition(CoreBridge.pages == [1, 2, 1, 1])
  let previous = model.galleries.map(\.id)
  CoreBridge.cancelNext = true
  await model.refresh()
  precondition(!model.loadFailed && model.galleries.map(\.id) == previous, "Cancellation must not become a network error")
  print("PASS: pagination limits, mode changes, unchanged mode")
 }
}
