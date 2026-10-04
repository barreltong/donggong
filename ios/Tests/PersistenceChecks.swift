import Foundation
import SwiftData

@main
struct SearchPersistenceChecks {
    @MainActor
    static func main() throws {
        let path = URL(fileURLWithPath: CommandLine.arguments[1])
        let schema = Schema([FavoriteRecord.self, HistoryRecord.self, GalleryCacheRecord.self, RecentSearchRecord.self])
        func open() throws -> LibraryStore {
            let configuration = ModelConfiguration(schema: schema, url: path)
            return LibraryStore(container: try ModelContainer(for: schema, configurations: configuration))
        }
        do {
            let store = try open()
            try store.addRecentSearch("language:korean")
            try store.addRecentSearch("4229001")
            try store.addRecentSearch("language:korean")
            FileHandle.standardOutput.write(Data("history: \(store.recentSearches())\n".utf8))
            precondition(store.recentSearches() == ["language:korean", "4229001"])
            try store.toggleFavorite(.tag("language:korean"))
            let gallery = try JSONDecoder().decode(Gallery.self, from: Data("{\"id\":7,\"title\":\"Persistence check\"}".utf8))
            try store.recordView(gallery)
            let history = try store.historyIDs()
            precondition(history == [7])
        }
        do {
            let store = try open()
            FileHandle.standardOutput.write(Data("history: \(store.recentSearches())\n".utf8))
            precondition(store.recentSearches() == ["language:korean", "4229001"])
            precondition(store.favorites.containsTag("language:korean"))
            let history = try store.historyIDs()
            precondition(history == [7])
            for index in 100..<155 {
                let data = Data("{\"id\":\(index),\"title\":\"History limit check\"}".utf8)
                try store.recordView(JSONDecoder().decode(Gallery.self, from: data))
            }
            let limitedHistory = try store.historyIDs()
            precondition(limitedHistory.count == 50 && limitedHistory.first == 154 && limitedHistory.last == 105)
            for index in 0..<25 { try store.addRecentSearch("query\(index)") }
            precondition(store.recentSearches().count == 20)
            precondition(store.recentSearches().first == "query24")
            try store.removeRecentSearch("query24")
            precondition(!store.recentSearches().contains("query24"))
            try store.clearRecentSearches()
            precondition(store.recentSearches().isEmpty)
            precondition(store.favorites.containsTag("language:korean"))
        }
        do {
            let store = try open()
            precondition(store.recentSearches().isEmpty)
            precondition(store.favorites.containsTag("language:korean"))
        }
        print("PASS: disk persistence, ID history, deduplication, 20-entry limit, individual deletion, clear history, favorite retention")
    }
}
