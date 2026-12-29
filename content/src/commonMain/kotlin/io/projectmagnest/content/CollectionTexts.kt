package io.projectmagnest.content

/** @param id on the server. @param isHidden as far as the app knows. */
data class NamedCollection(val id: String, val name: String, val isHidden: Boolean = false)

/** What the user wrote about a collection. An empty description means none. */
data class CollectionTexts(val name: String = "", val description: String = "") {

    /** As the server stores them. */
    fun trimmed() = CollectionTexts(name.trim(), description.trim())

    operator fun get(field: CollectionField): String = when (field) {
        CollectionField.NAME -> name
        CollectionField.DESCRIPTION -> description
    }

    fun with(field: CollectionField, text: String): CollectionTexts = when (field) {
        CollectionField.NAME -> copy(name = text)
        CollectionField.DESCRIPTION -> copy(description = text)
    }
}

/** @param limit in characters as the server counts them, see [characterCount]. */
enum class CollectionField(val limit: Int) {
    NAME(100),
    DESCRIPTION(2000),
    ;

    fun isTooLong(text: String): Boolean = text.trim().characterCount() > limit
}

val CollectionEntry.Collection.named: NamedCollection get() = NamedCollection(id, name, isHidden)

val CollectionEntry.Collection.texts: CollectionTexts get() = CollectionTexts(name, description.orEmpty())

enum class NameProblem { EMPTY, TOO_LONG, TAKEN, RESERVED }

private val Reserved = setOf("unsorted", "magpie")

/** The server's rules for a collection's name (CORE-COL-3), as far as the phone can check them: whether it is taken, only the server knows. */
fun nameProblemOf(name: String): NameProblem? {
    val trimmed = name.trim()
    return when {
        trimmed.isEmpty() -> NameProblem.EMPTY
        CollectionField.NAME.isTooLong(trimmed) -> NameProblem.TOO_LONG
        trimmed.lowercase() in Reserved -> NameProblem.RESERVED
        else -> null
    }
}
