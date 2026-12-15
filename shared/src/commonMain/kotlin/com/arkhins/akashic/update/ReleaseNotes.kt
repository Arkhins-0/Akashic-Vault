package com.arkhins.akashic.update

/** One piece of a line of release notes, and how it is written. */
data class NoteSpan(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false)

/** One block of release notes: a heading, a list item, a paragraph or a block of code. */
sealed interface NoteBlock {
    /** [level] 1 for the biggest ("# Title"), 3 and up for a section ("### Fixes"). */
    data class Heading(val level: Int, val spans: List<NoteSpan>) : NoteBlock
    /** [depth] 0 for a top item, 1 and up for one nested under it. */
    data class Item(val depth: Int, val spans: List<NoteSpan>) : NoteBlock
    data class Paragraph(val spans: List<NoteSpan>) : NoteBlock
    data class Code(val text: String) : NoteBlock
}

/**
 * GitHub's release notes are Markdown. This reads the part of it release notes use (headings,
 * lists, bold, italic, code, links) so the update sheet can draw it, where printing it as it
 * comes shows every #, - and ** on screen.
 */
object ReleaseNotes {
    private val HEADING = Regex("^\\s{0,3}(#{1,6})\\s+(.*?)\\s*#*\\s*$")
    private val ITEM = Regex("^(\\s*)(?:[-*+]|\\d{1,3}[.)])\\s+(.*)$")
    private val RULE = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
    private val TASK = Regex("^\\[[ xX]\\]\\s+")
    private val TABLE_RULE = Regex("^\\s*\\|?[\\s:|-]+\\|[\\s:|-]*$")
    private val IMAGE = Regex("!\\[([^\\]]*)\\]\\([^)]*\\)")
    private val LINK = Regex("\\[([^\\]]+)\\]\\([^)]*\\)")
    private val AUTOLINK = Regex("<(https?://[^>\\s]+)>")
    private val PULL = Regex("https?://github\\.com/[\\w.-]+/[\\w.-]+/(?:pull|issues)/(\\d+)")
    private val COMPARE = Regex("https?://github\\.com/[\\w.-]+/[\\w.-]+/compare/(\\S+)")
    private val BREAK = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val TAG = Regex("</?[a-zA-Z][^>]*>")
    private val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val STRIKE = Regex("~~(.+?)~~")
    /** A first heading that only says these are the notes: the sheet says so itself. */
    private val TITLES = setOf("whats changed", "what changed", "whats new", "changelog", "release notes", "changes")

    /** [markdown] as blocks, in order. A first heading that only repeats [version] or says "What's changed" is left out. */
    fun blocks(markdown: String, version: String = ""): List<NoteBlock> {
        val out = mutableListOf<NoteBlock>()
        val paragraph = StringBuilder()
        fun endParagraph() {
            if (paragraph.isNotBlank()) {
                val spans = inline(paragraph.toString().trim())
                // A short line that is bold from end to end is a section's title ("**Fixes**").
                val title = spans.isNotEmpty() && spans.all { it.bold && !it.code } && spans.joinToString("") { it.text }.length <= 60
                out += if (title) NoteBlock.Heading(3, spans.map { it.copy(bold = false) }) else NoteBlock.Paragraph(spans)
            }
            paragraph.clear()
        }
        var fence: StringBuilder? = null
        for (raw in COMMENT.replace(markdown.replace("\r\n", "\n").replace('\r', '\n'), "").split('\n')) {
            val line = raw.trimEnd()
            val code = fence
            if (code != null) {
                if (line.trimStart().startsWith("```") || line.trimStart().startsWith("~~~")) {
                    if (code.isNotBlank()) out += NoteBlock.Code(code.toString().trimEnd('\n'))
                    fence = null
                } else code.append(line).append('\n')
                continue
            }
            val text = line.trim()
            when {
                text.startsWith("```") || text.startsWith("~~~") -> { endParagraph(); fence = StringBuilder() }
                text.isEmpty() -> endParagraph()
                RULE.matches(line) || TABLE_RULE.matches(line) && '-' in line && '|' in line -> endParagraph()
                // GitHub's own last line: a link to the diff, which means nothing in the app.
                text.startsWith("**Full Changelog**", ignoreCase = true) -> endParagraph()
                HEADING.matches(line) -> {
                    endParagraph()
                    val m = HEADING.find(line)!!
                    val spans = inline(m.groupValues[2])
                    if (spans.isNotEmpty()) out += NoteBlock.Heading(m.groupValues[1].length, spans)
                }
                ITEM.matches(line) -> {
                    endParagraph()
                    val m = ITEM.find(line)!!
                    val indent = m.groupValues[1].fold(0) { n, ch -> n + if (ch == '\t') 4 else 1 }
                    val spans = inline(TASK.replace(m.groupValues[2], ""))
                    if (spans.isNotEmpty()) out += NoteBlock.Item((indent / 2).coerceAtMost(3), spans)
                }
                // A line set in under a list item carries that item on.
                line.startsWith("  ") && paragraph.isEmpty() && out.lastOrNull() is NoteBlock.Item -> {
                    val last = out.removeAt(out.lastIndex) as NoteBlock.Item
                    out += last.copy(spans = last.spans + NoteSpan(" ") + inline(text))
                }
                text.startsWith(">") -> { if (paragraph.isNotEmpty()) paragraph.append(' '); paragraph.append(text.trimStart('>', ' ')) }
                text.startsWith("|") -> { endParagraph(); out += NoteBlock.Paragraph(inline(text.trim('|').split('|').joinToString(" · ") { it.trim() })) }
                else -> { if (paragraph.isNotEmpty()) paragraph.append(' '); paragraph.append(text) }
            }
        }
        fence?.let { if (it.isNotBlank()) out += NoteBlock.Code(it.toString().trimEnd('\n')) }
        endParagraph()
        // The sheet's own title already says which version and that these are the changes.
        val first = out.firstOrNull()
        val opening = (first as? NoteBlock.Heading)?.spans ?: (first as? NoteBlock.Paragraph)?.spans
        if (opening != null) {
            val said = opening.joinToString("") { it.text }.lowercase()
            val plain = said.filter { it.isLetterOrDigit() || it == ' ' }.trim()
            if (said.length <= 60 && (plain in TITLES || version.isNotBlank() && version.lowercase() in said)) out.removeAt(0)
        }
        return out
    }

    /** One line's text split where its writing changes: **bold**, *italic*, `code`. Links keep only their words. */
    fun inline(source: String): List<NoteSpan> {
        val s = tidy(source)
        val out = mutableListOf<NoteSpan>()
        val plain = StringBuilder()
        var bold = false
        var italic = false
        fun flush() {
            if (plain.isNotEmpty()) out += NoteSpan(plain.toString(), bold, italic)
            plain.clear()
        }
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            val two = if (s.startsWith("**", i)) "**" else if (s.startsWith("__", i)) "__" else null
            // Three marks together are bold and italic at once.
            val three = if (s.startsWith("***", i)) "***" else if (s.startsWith("___", i)) "___" else null
            when {
                three != null && (if (bold && italic) closes(s, i, three) else opens(s, i, three)) -> {
                    flush()
                    val on = !(bold && italic)
                    bold = on; italic = on; i += 3
                }
                ch == '\\' && i + 1 < s.length && s[i + 1] in "\\`*_{}[]()#+-.!~>|" -> { plain.append(s[i + 1]); i += 2 }
                ch == '`' -> {
                    val end = s.indexOf('`', i + 1)
                    if (end > i) { flush(); out += NoteSpan(s.substring(i + 1, end), bold, italic, code = true); i = end + 1 } else { plain.append(ch); i++ }
                }
                two != null && (if (bold) closes(s, i, two) else opens(s, i, two)) -> { flush(); bold = !bold; i += 2 }
                two == null && (ch == '*' || ch == '_') && (if (italic) closes(s, i, ch.toString()) else opens(s, i, ch.toString())) -> { flush(); italic = !italic; i++ }
                else -> { plain.append(ch); i++ }
            }
        }
        flush()
        return out
    }

    /** Whether the [mark] at [i] starts bold or italic: text follows it, and it is closed further on. A _ inside a word (API_URL) never does. */
    private fun opens(s: String, i: Int, mark: String): Boolean {
        val after = s.getOrNull(i + mark.length) ?: return false
        if (after.isWhitespace()) return false
        if (mark[0] == '_' && i > 0 && s[i - 1].isLetterOrDigit()) return false
        var j = s.indexOf(mark, i + mark.length)
        while (j >= 0) {
            // A single mark isn't closed by half of a double one.
            val partOfDouble = mark.length == 1 && (s.getOrNull(j + 1) == mark[0] || s[j - 1] == mark[0])
            if (!partOfDouble && closes(s, j, mark)) return true
            j = s.indexOf(mark, j + if (partOfDouble) 2 else 1)
        }
        return false
    }

    private fun closes(s: String, i: Int, mark: String): Boolean =
        i > 0 && !s[i - 1].isWhitespace() && (mark[0] != '_' || s.getOrNull(i + mark.length)?.isLetterOrDigit() != true)

    /** Links and pictures down to their words, a pull request's address down to its number, HTML taken out. */
    private fun tidy(s: String): String {
        var t = IMAGE.replace(s) { it.groupValues[1] }
        t = LINK.replace(t) { it.groupValues[1] }
        t = AUTOLINK.replace(t) { it.groupValues[1] }
        t = PULL.replace(t) { "#" + it.groupValues[1] }
        t = COMPARE.replace(t) { it.groupValues[1] }
        t = BREAK.replace(t, " ")
        t = TAG.replace(t, "")
        t = STRIKE.replace(t) { it.groupValues[1] }
        return t.trim()
    }
}
