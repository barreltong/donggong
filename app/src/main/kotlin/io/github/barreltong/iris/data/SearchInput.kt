package io.github.barreltong.iris.data

/** Confirmed tags never pass through the draft parser again, so boundaries cannot merge. */
data class SearchInput(val tags: List<String> = emptyList(), val draft: String = "") {
    val isEmpty: Boolean get() = tags.isEmpty() && draft.isBlank()
    val query: String get() = tags.joinToString(" ")

    private fun draftLabels(): List<String> = draft.trim().split(Regex("\\s+(?=-?[A-Za-z][A-Za-z_]*:)"))

    val completionDraft: String get() = draftLabels().lastOrNull().orEmpty()

    fun completeSuggestion(label: String): SearchInput {
        val negative = completionDraft.trimStart().startsWith('-')
        val previous = copy(draft = draftLabels().dropLast(1).joinToString(" ")).confirm()
        // 앞서 입력한 태그와 미완성 분류를 보존하고, 현재 후보만 확정합니다.
        return previous.addTag((if (negative) "-" else "") + label, replaceDraft = previous.draft.isBlank())
    }

    val canConfirm: Boolean get() = draft.isNotBlank() && draftLabels().all { part ->
        ':' !in part || part.substringAfter(':').isNotBlank()
    }

    fun addTag(label: String, replaceDraft: Boolean = true): SearchInput {
        val tag = TagInfo.normalizeTagLabel(label)
        if (tag.isBlank() || (':' in tag && tag.substringAfter(':').isBlank())) return this
        return copy(tags = (tags + tag).distinct(), draft = if (replaceDraft) "" else draft)
    }

    fun confirm(): SearchInput {
        if (draft.isBlank()) return copy(draft = "")
        if (!canConfirm) return this
        return draftLabels().fold(copy(draft = "")) { input, label -> input.addTag(label) }
    }

    fun remove(index: Int): SearchInput = copy(tags = tags.filterIndexed { i, _ -> i != index })

    fun edit(index: Int): SearchInput {
        val tag = tags.getOrNull(index) ?: return this
        if (draft.isNotBlank() && !canConfirm) return this
        // Preserve a different pending tag instead of throwing away unfinished typing.
        val confirmed = confirm()
        return confirmed.copy(tags = confirmed.tags.filter { it != tag }, draft = tag.replace('_', ' '))
    }

    companion object {
        fun restore(query: String, savedTags: List<String>? = null): SearchInput {
            if (savedTags != null) return SearchInput(tags = savedTags.map(TagInfo::normalizeTagLabel).filter(String::isNotBlank).distinct())
            // Only legacy strings need heuristics; confirmed chip boundaries are explicit.
            return QueryText.parts(query).fold(SearchInput()) { input, range -> input.addTag(query.substring(range)) }
        }
    }
}

data class RecentSearch(val query: String, val tags: List<String>) {
    val displayLabel: String get() = tags.joinToString(" · ") { it.replace('_', ' ') }
    fun input(): SearchInput = SearchInput.restore(query, tags)
}
