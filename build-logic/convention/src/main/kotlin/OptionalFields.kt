/**
 * Takes [fields] (by schema) out of the `required` lists of a bundled OpenAPI description. Fails when one is not there: then the
 * description has changed and the list in the build file is out of date.
 */
internal fun withOptionalFields(description: String, fields: Map<String, List<String>>): String {
    val left = fields.mapValues { it.value.toMutableSet() }
    var schema: String? = null
    var isInRequired = false
    val lines = description.lines().filter { line ->
        val indent = line.length - line.trimStart().length
        if (line.isNotBlank() && indent <= SCHEMA_INDENT) {
            schema = line.trim().removeSuffix(":").takeIf { indent == SCHEMA_INDENT }
            isInRequired = false
        } else if (indent == SCHEMA_INDENT + 2 && !line.trimStart().startsWith("- ")) {
            isInRequired = line.trim() == "required:"
        }
        !(isInRequired && left[schema]?.remove(line.trim().removePrefix("- ")) == true)
    }
    val missing = left.filterValues { it.isNotEmpty() }
    check(missing.isEmpty()) { "Not required in the API description: $missing" }
    return lines.joinToString("\n")
}

/** `components: schemas: Name:` */
private const val SCHEMA_INDENT = 4
