import Foundation
@main struct Checks {
 static func main() {
  let tag = TagSuggestion(tag: "sample tag", count: 3, type: "artist")
  precondition(TagCompletion.token(in: "language:korean\tartist:sa") == "artist:sa")
  precondition(TagCompletion.term(in: "artist:sa") == "sa")
  precondition(TagCompletion.token(in: "artist:sample_tag ").isEmpty)
  precondition(TagCompletion.applying(tag, to: "language:korean artist:sa") == "language:korean artist:sample_tag ")
  precondition(TagCompletion.applying(tag, to: "language:korean ") == "language:korean artist:sample_tag ")
  precondition(TagCompletion.matches([tag, TagSuggestion(tag: "sample", count: 1, type: "group")], token: "artist:sa") == [tag])
  precondition(TagCompletion.appending("artist:sample_tag", to: "language:korean") == "language:korean artist:sample_tag ")
  precondition(TagCompletion.appending("language:korean", to: "language:korean ") == "language:korean ")
  precondition(TagCompletion.appending("language:korean artist:sample_tag", to: "group:example ") == "group:example language:korean artist:sample_tag ")
  precondition(TagInfo.normalizeQuery("artist:sample name tag:full color language:korean") == "artist:sample_name tag:full_color language:korean")
  precondition(TagInfo.normalizeQuery("full color") == "full_color")
  precondition(TagInfo.normalizeQuery("full_color language:korean") == "full_color language:korean")
  precondition(TagInfo.normalizeQuery("language:korean full color") == "language:korean full_color")
  precondition(TagCompletion.token(in: "language:korean artist:sample na") == "artist:sample na")
  precondition(TagCompletion.term(in: "artist:sample na") == "sample_na")
  precondition(TagCompletion.applying(tag, to: "language:korean artist:sample na") == "language:korean artist:sample_tag ")
  precondition(TagCompletion.applying(TagSuggestion(tag: "full color", count: 1, type: "tag"), to: "full co") == "tag:full_color ")
  precondition(TagInfo.normalizeQuery("artist:sample_name full_color") == "artist:sample_name full_color")
  print("PASS: autocomplete token parsing, namespace filtering, replacement and multi-tag continuation")
 }
}
