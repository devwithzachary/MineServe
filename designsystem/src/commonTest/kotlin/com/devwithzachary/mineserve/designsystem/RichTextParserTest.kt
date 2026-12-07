package com.devwithzachary.mineserve.designsystem

import com.devwithzachary.mineserve.designsystem.components.RichTextBlock
import com.devwithzachary.mineserve.designsystem.components.parseRichText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RichTextParserTest {

    @Test
    fun `parses Modrinth html banner and linked badge images cleanly`() {
        val raw = """
            <p><img src="https://cdn.modrinth.com/data/cached_images/banner.png" alt="banner"></p>
            <center>
            <a href="https://modrinth.com/mod/testosterone/versions">
              <img src="https://wsrv.nl/?url=https%3A%2F%2Fcdn.jsdelivr.net%2Fmodrinth_vector.svg&amp;w=100&amp;h=100" alt="Modrinth">
            </a>
            <a href="https://github.com/example/repo">
              <img src="https://wsrv.nl/?url=https%3A%2F%2Fcdn.jsdelivr.net%2Fgithub_vector.svg&amp;w=100" alt="GitHub">
            </a>
            </center>
            <h2>Features</h2>
            <ul>
              <li>Adds <strong>new recipes</strong> and <code>create:dough</code></li>
            </ul>
        """.trimIndent()

        val blocks = parseRichText(raw)
        assertTrue(blocks.any { it is RichTextBlock.ImageBanner && it.imageUrl == "https://cdn.modrinth.com/data/cached_images/banner.png" })
        val badges = blocks.filterIsInstance<RichTextBlock.LinkBadges>()
        assertEquals(1, badges.size)
        assertEquals(listOf("Modrinth", "GitHub"), badges.first().badges.map { it.label })
        assertTrue(blocks.any { it is RichTextBlock.Heading && it.spans.first().text == "Features" })
        val bullet = blocks.filterIsInstance<RichTextBlock.BulletItem>().first()
        assertTrue(bullet.spans.any { it.bold && it.text == "new recipes" })
        assertTrue(bullet.spans.any { it.code && it.text == "create:dough" })
    }

    @Test
    fun `strips script tags and rejects non-http links`() {
        val raw = """
            <script>alert('xss')</script>
            <p>Safe <a href="javascript:alert(1)">bad</a> and <a href="https://mineserve.app">good</a> &amp; more.</p>
        """.trimIndent()

        val blocks = parseRichText(raw)
        val para = blocks.filterIsInstance<RichTextBlock.Paragraph>().single()
        val combined = para.spans.joinToString("") { it.text }
        assertFalse(combined.contains("alert"))
        assertTrue(combined.contains("Safe bad and good & more."))
        assertEquals(listOf("https://mineserve.app"), para.spans.mapNotNull { it.linkUrl })
    }

    @Test
    fun `parses markdown headings code blocks and dividers`() {
        val raw = """
            # Overview
            ---
            ```
            val x = 1
            ```
        """.trimIndent()

        val blocks = parseRichText(raw)
        assertTrue(blocks[0] is RichTextBlock.Heading)
        assertTrue(blocks[1] is RichTextBlock.Divider)
        assertEquals("val x = 1", (blocks[2] as RichTextBlock.CodeBlock).code)
    }
}
