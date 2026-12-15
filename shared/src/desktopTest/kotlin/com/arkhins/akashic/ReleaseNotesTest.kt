package com.arkhins.akashic

import com.arkhins.akashic.update.NoteBlock
import com.arkhins.akashic.update.NoteSpan
import com.arkhins.akashic.update.ReleaseNotes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Release notes come from GitHub as Markdown; the update sheet draws them, so no # - or ** shows. */
class ReleaseNotesTest {
    private fun text(spans: List<NoteSpan>) = spans.joinToString("") { it.text }

    private val notes = """
        ## What's Changed

        ### Improvements
        - **Start pages** show one card per place
          with its parts as chips
        - Key rows fit on `one line`
            - nested *detail* here
        * Reads `API_URL` and ZZ_SNAKE_CASE as they are

        ---

        ### Fixes
        1. The update sheet no longer shows symbols by @zz in https://github.com/zz/app/pull/12
        2. See [the site](https://example.com/zz) for more

        A closing line
        that wraps.

        **Full Changelog**: https://github.com/zz/app/compare/v1...v2
    """.trimIndent()

    @Test
    fun headingsListsAndParagraphsAreToldApart() {
        val b = ReleaseNotes.blocks(notes)
        // "What's Changed" only repeats the sheet's own label; the divider and GitHub's diff link go too.
        assertEquals(
            listOf("H3 Improvements", "I0 Start pages show one card per place with its parts as chips", "I0 Key rows fit on one line", "I2 nested detail here",
                "I0 Reads API_URL and ZZ_SNAKE_CASE as they are", "H3 Fixes", "I0 The update sheet no longer shows symbols by @zz in #12",
                "I0 See the site for more", "P A closing line that wraps."),
            b.map {
                when (it) {
                    is NoteBlock.Heading -> "H${it.level} " + text(it.spans)
                    is NoteBlock.Item -> "I${it.depth} " + text(it.spans)
                    is NoteBlock.Paragraph -> "P " + text(it.spans)
                    is NoteBlock.Code -> "C " + it.text
                }
            },
        )
        // Nothing of the Markdown itself is left to show.
        assertTrue(b.none { blk -> listOf("**", "###", "`", "](").any { it in blk.toString() } })
    }

    @Test
    fun boldItalicAndCodeAreMarked() {
        assertEquals(
            listOf(NoteSpan("Start pages", bold = true), NoteSpan(" show ", ), NoteSpan("one", italic = true), NoteSpan(" card and "), NoteSpan("a_b", code = true)),
            ReleaseNotes.inline("**Start pages** show *one* card and `a_b`"),
        )
        // An underscore inside a name is a letter, and a lone star stays a star.
        assertEquals(listOf(NoteSpan("Set API_URL and MY_KEY, 2 * 3")), ReleaseNotes.inline("Set API_URL and MY_KEY, 2 * 3"))
        assertEquals(listOf(NoteSpan("both", bold = true, italic = true)), ReleaseNotes.inline("***both***").filter { it.text.isNotEmpty() })
        assertEquals(listOf(NoteSpan("under", italic = true), NoteSpan(" and "), NoteSpan("strong", bold = true)), ReleaseNotes.inline("_under_ and __strong__"))
    }

    @Test
    fun aFirstHeadingThatRepeatsTheVersionIsLeftOut() {
        val b = ReleaseNotes.blocks("# Akashic 0.0.0.9\n\nSmall fixes.\n\n```\nzz --flag\n```", version = "0.0.0.9")
        assertEquals(listOf(NoteBlock.Paragraph(listOf(NoteSpan("Small fixes."))), NoteBlock.Code("zz --flag")), b)
        assertEquals(emptyList(), ReleaseNotes.blocks("  \n\n"))
    }

    @Test
    fun aBoldLineIsASectionTitleAndTheOpeningLineWithTheVersionGoes() {
        val b = ReleaseNotes.blocks("Akashic Vault beta 0.0.0.9\n\n**GitHub keys**\n- Add a key from the vault\n\nA line that mentions 0.0.0.9 further down stays.", version = "0.0.0.9")
        assertEquals(
            listOf(
                NoteBlock.Heading(3, listOf(NoteSpan("GitHub keys"))), NoteBlock.Item(0, listOf(NoteSpan("Add a key from the vault"))),
                NoteBlock.Paragraph(listOf(NoteSpan("A line that mentions 0.0.0.9 further down stays."))),
            ), b,
        )
    }
}
