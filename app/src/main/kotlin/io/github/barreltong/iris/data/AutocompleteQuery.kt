package io.github.barreltong.iris.data

/** 입력 중인 태그의 분류를 요청에도 유지합니다. 밑줄과 공백은 같은 값으로 취급합니다. */
data class AutocompleteQuery(val namespace: String?, val term: String) {
    val request: String get() = if (namespace == null) term else "$namespace:$term"

    fun accepts(suggestion: TagSuggestion): Boolean = namespace == null ||
        namespace == canonicalNamespace(suggestion.type)

    companion object {
        private val namespaces = setOf("artist", "group", "female", "male", "tag", "character", "parody", "language", "type")

        private fun canonicalNamespace(value: String): String = when (val normalized = value.trim().lowercase()) {
            "series" -> "parody"
            else -> normalized
        }

        fun from(draft: String): AutocompleteQuery? {
            val value = draft.trim().removePrefix("-").trim()
            if (':' !in value) {
                val term = TagInfo.normalizeTagValue(value)
                return if (term.length >= 2) AutocompleteQuery(null, term) else null
            }
            val namespace = canonicalNamespace(value.substringBefore(':'))
            if (namespace !in namespaces) return null
            // 분류만 입력한 경우에도 해당 분류의 후보를 받을 수 있습니다.
            return AutocompleteQuery(namespace, TagInfo.normalizeTagValue(value.substringAfter(':')))
        }
    }
}
