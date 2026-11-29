package io.github.barreltong.iris.data

/** Exact namespace-aware AND filtering; bare tags match values in any namespace. */
object FavoriteTagFilter {
    fun matches(gallery: Gallery, terms: List<String>): Boolean {
        if (terms.isEmpty()) return true
        val labels = buildSet {
            gallery.tags.forEach { add(canonical(it)) }
            gallery.artists.forEach { add(canonical("artist:$it")) }
            gallery.groups.forEach { add(canonical("group:$it")) }
            gallery.characters.forEach { add(canonical("character:$it")) }
            gallery.parodys.forEach { add(canonical("series:$it")) }
            gallery.language?.takeIf(String::isNotBlank)?.let { add(canonical("language:$it")) }
        }
        return terms.all { term ->
            val negative = term.startsWith('-')
            val raw = term.removePrefix("-")
            val query = canonical(raw)
            val found = if (':' in raw) query in labels else labels.any { it.substringAfter(':') == query.substringAfter(':') }
            if (negative) !found else found
        }
    }

    private fun canonical(label: String): String {
        val info = TagInfo.parse(label)
        return "${Favorites.canonicalType(info.type)}:${info.value}".lowercase()
    }
}
