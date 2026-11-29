package io.github.barreltong.iris.data

/** Keeps namespace values with spaces together, matching the iOS search grammar. */
object QueryText {
    fun parts(query: String): List<IntRange> {
        val parts = mutableListOf<IntRange>()
        Regex("\\S+").findAll(query).forEach { match ->
            val last = parts.lastOrNull()
            if (last != null) {
                val previous = query.substring(last)
                val named = ':' in previous
                val standalone = previous.startsWith("language:") || previous.startsWith("gallery:")
                val boundary = ('_' in previous && previous.none(Char::isWhitespace)) || (!named && '_' in match.value)
                if (':' !in match.value && !standalone && !boundary) {
                    parts[parts.lastIndex] = last.first..match.range.last
                    return@forEach
                }
            }
            parts.add(match.range)
        }
        return parts
    }

    fun normalize(query: String): String = parts(query).joinToString(" ") {
        query.substring(it).trim().replace(Regex("\\s+"), "_")
    }

    fun token(query: String): String = if (query.lastOrNull()?.isWhitespace() == true) ""
        else parts(query).lastOrNull()?.let { query.substring(it) }.orEmpty()

    fun term(query: String): String = token(query).substringAfter(':').trim().replace(Regex("\\s+"), "_")

    fun apply(query: String, label: String): String {
        val prefix = if (token(query).isEmpty()) query else query.take(parts(query).last().first)
        return prefix + normalize(label) + " "
    }
}
