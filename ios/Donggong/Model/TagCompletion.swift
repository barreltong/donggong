import Foundation

/// Shared token handling for the home search field and search tab.
enum TagCompletion {
    static func token(in query: String) -> String {
        guard query.last?.isWhitespace != true else { return "" }
        return String(query[activeRange(in: query)])
    }

    static func term(in token: String) -> String {
        guard let separator = token.firstIndex(of: ":") else { return TagInfo.normalizeValue(token) }
        return TagInfo.normalizeValue(String(token[token.index(after: separator)...]))
    }

    static func matches(_ suggestions: [TagSuggestion], token: String) -> [TagSuggestion] {
        guard let separator = token.firstIndex(of: ":") else { return suggestions }
        let kind = token[..<separator].lowercased()
        return suggestions.filter { $0.type.lowercased() == kind }
    }

    private static func activeRange(in query: String) -> Range<String.Index> {
        guard let last = TagInfo.queryParts(query).last else { return query.endIndex..<query.endIndex }
        return last.startIndex..<query.endIndex
    }

    static func appending(_ text: String, to query: String) -> String {
        var tokens = TagInfo.normalizeQuery(query).split(separator: " ").map(String.init)
        for token in TagInfo.normalizeQuery(text).split(separator: " ").map(String.init) {
            if !tokens.contains(token) { tokens.append(token) }
        }
        return tokens.isEmpty ? "" : tokens.joined(separator: " ") + " "
    }

    static func applying(_ suggestion: TagSuggestion, to query: String) -> String {
        let label = TagInfo.normalizeLabel(suggestion.fullTag)
        guard !token(in: query).isEmpty else { return query + label + " " }
        let range = activeRange(in: query)
        return String(query[..<range.lowerBound]) + label + " "
    }
}
