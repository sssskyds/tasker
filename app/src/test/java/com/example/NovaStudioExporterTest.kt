package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.example.ui.nova.NovaStudioExporter
import com.example.util.NovaEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class NovaStudioExporterTest {
    private fun body(source: String) =
        NovaStudioExporter.buildStudioHtml("t", source).substringAfter("<body>").substringBefore("</body>")

    private fun docxParts(source: String): Map<String, ByteArray> {
        val bytes = NovaStudioExporter.buildDocxBytes("t", source)
        File("build/test-docx").apply { mkdirs() }.resolve("sample.docx").writeBytes(bytes)
        return ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes() }
        }
    }

    @Test
    fun footnoteNamesCannotInjectHtml() {
        val html = body("hi [^x\"><img src=q onerror=alert(1)>]\n\n[^x\"><img src=q onerror=alert(1)>]: note")
        assertFalse(html.contains("<img"))
        assertTrue(body("see [^1]\n\n[^1]: note").contains("href=\"#fn-1\""))
    }

    @Test
    fun formattingInsideALinkAddressDoesNotBreakTheLink() {
        val html = body("[a **b**](https://e.com/*x*?q=~1~) and [c](https://e.com)")
        assertTrue(html, html.contains("<a href=\"https://e.com/*x*?q=~1~\">a <strong>b</strong></a>"))
        assertTrue(html, html.contains("<a href=\"https://e.com\">c</a>"))
    }

    @Test
    fun inlineMathIsEscapedOnceAndPricesAreNotMath() {
        assertTrue(body("x \$a < b\$ y").contains("data-tex=\"a &lt; b\""))
        assertTrue(body("x \$a < b\$ y").contains(">a &lt; b</span>"))
        assertFalse(body("costs \$5 and \$10 total").contains("data-tex"))
        assertFalse(body("\$5/\$10").contains("data-tex"))
        assertTrue(body("\$x\$, \$y_1\$").split("data-tex=\"").size == 3)
    }

    @Test
    fun latexCommandsAreReadAsWholeWords() {
        val html = body("\$\\left( x \\right) \\leftarrow y \\le z \\leq w\$")
        assertTrue(html, html.contains(">( x ) \u2190 y \u2264 z \u2264 w</span>"))
    }

    @Test
    fun checklistTogglesOnlyTaskLinesAndMatchesTheRenderedPage() {
        val note = "- [ ] a\ntext [ ] b\n1. [x] c [ ]"
        assertEquals("- [x] a\ntext [ ] b\n1. [x] c [ ]", NovaStudioExporter.toggleTaskLine(note, 0, true))
        assertEquals(note, NovaStudioExporter.toggleTaskLine(note, 1, true))
        assertEquals("- [ ] a\ntext [ ] b\n1. [ ] c [ ]", NovaStudioExporter.toggleTaskLine(note, 2, false))

        val before = NovaStudioExporter.buildStudioHtml("t", note)
        val after = NovaStudioExporter.buildStudioHtml("t", NovaStudioExporter.toggleTaskLine(note, 0, true))
        assertFalse(before == after)
        assertEquals(after, NovaStudioExporter.withTaskToggled(before, 0, true))
    }

    @Test
    fun docxIsWellOrderedAndKeepsLinks() {
        val parts = docxParts(
            "---\nowner: me\n---\n# Title\n\n[TOC]\n\ntext **b** *i* ~~s~~ ==h== `c` \$\\alpha\$ H~2~O x^2^ bad\u0001char\n\n> [!TIP]\n> tip\n\n> quote\n\n" +
                "| a | b |\n|:-:|--:|\n| 1 | [x](https://e.com/t) |\n\n- [ ] task\n\n```c\nint a;\n```\n\n---\n\n" +
                "[site](https://e.com/?a=1&b=2) [mail](mailto:a@e.com) [file](notes/a.md)"
        )
        val factory = DocumentBuilderFactory.newInstance()
        val doc = factory.newDocumentBuilder().parse(parts.getValue("word/document.xml").inputStream())
        val rels = String(parts.getValue("word/_rels/document.xml.rels"))
        assertTrue(rels.contains("Target=\"https://e.com/?a=1&amp;b=2\"") && rels.contains("mailto:a@e.com"))
        assertEquals(3, doc.getElementsByTagName("w:hyperlink").length)
        assertTrue(doc.documentElement.textContent.contains("(notes/a.md)"))

        // The order set by the WordprocessingML schema
        val order = mapOf(
            "w:pPr" to listOf("pBdr", "shd", "spacing", "ind", "jc"),
            "w:rPr" to listOf("rFonts", "b", "i", "strike", "color", "sz", "u", "shd", "vertAlign"),
            "w:tcPr" to listOf("tcW", "shd"),
            "w:tblPr" to listOf("tblW", "tblBorders", "tblCellMar")
        )
        order.forEach { (tag, expected) ->
            val nodes = doc.getElementsByTagName(tag)
            assertTrue(tag, nodes.length > 0)
            for (n in 0 until nodes.length) {
                val children = nodes.item(n).childNodes
                val names = (0 until children.length).mapNotNull { (children.item(it) as? Element)?.tagName?.removePrefix("w:") }
                assertEquals(tag, expected.filter { it in names }, names)
            }
        }
        val table = doc.getElementsByTagName("w:tbl").item(0)
        assertEquals("w:tblGrid", table.childNodes.item(1).nodeName)
    }

    @Test
    fun coloursStayOnUnchangedTextWhileTyping() {
        val red = SpanStyle(color = Color.Red)
        val old = AnnotatedString("int a; int b;", listOf(AnnotatedString.Range(red, 0, 3), AnnotatedString.Range(red, 7, 10)))
        fun colored(text: String) = NovaEngine.carryHighlight(old, text).let { r -> r.spanStyles.map { r.text.substring(it.start, it.end) } }
        assertEquals(listOf("int", "int"), colored("int abc; int b;"))
        assertEquals(listOf("int", "int"), colored("int; int b;"))
        assertEquals("", NovaEngine.carryHighlight(old, "").text)
        assertTrue(colored("zzz").isEmpty())
    }
}
