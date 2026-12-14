package ai.opencode.feature.auto

/**
 * Markdown flattened for a glanceable car row: code fences keep their code as one line, links
 * keep their text, and headings, bullets and emphasis markers go. The transcript still holds
 * the original.
 */
fun carPlainText(markdown: String): String {
    var text = markdown
    text = Regex("```[^\\n]*\\n([\\s\\S]*?)```").replace(text) { it.groupValues[1] }
    text = Regex("`([^`]*)`").replace(text) { it.groupValues[1] }
    text = Regex("!\\[([^]]*)]\\([^)]*\\)").replace(text) { it.groupValues[1] }
    text = Regex("\\[([^]]*)]\\([^)]*\\)").replace(text) { it.groupValues[1] }
    text = Regex("(?m)^\\s{0,3}#{1,6}\\s*").replace(text, "")
    text = Regex("(?m)^\\s*(?:[>*+-]|\\d+\\.)\\s+").replace(text, "")
    text = text.replace("**", "").replace("__", "")
    text = Regex("(?<!\\w)[*_](?=\\S)|(?<=\\S)[*_](?!\\w)").replace(text, "")
    return text.replace(Regex("\\s+"), " ").trim()
}
