package com.example.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle

/**
 * Parses Task Tracker's light markdown (**bold**, *italic*, __underline__, `code`, [text](url))
 * and auto-linkifies bare URLs, www. domains, and email addresses safely into Compose AnnotatedString.
 */
object RichTextMarkdown {
    private val mdLinkRegex = Regex(
        """\[([^\]]+)\]\((https?://[^\s)]+(?:\([^\s)]*\)[^\s)]*)*|www\.[^\s)]+(?:\([^\s)]*\)[^\s)]*)*|mailto:[^\s)]+|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,})\)"""
    )
    private val bareUrlOrEmailRegex = Regex(
        """\bhttps?://[^\s<]+|\bwww\.[^\s<]+|\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"""
    )
    private val inlineStyleRegex = Regex(
        """\*\*([^*]+)\*\*|(?<![A-Za-z0-9_])__([^_]+)__(?![A-Za-z0-9_])|\*([^*]+)\*|`([^`]+)`"""
    )

    fun toAnnotatedString(
        source: String,
        linkColor: Color,
        codeBackground: Color,
        monoFamily: FontFamily
    ): AnnotatedString {
        if (source.isEmpty()) return AnnotatedString("")
        return buildAnnotatedString {
            var idx = 0
            val matches = mdLinkRegex.findAll(source).toList()
            for (m in matches) {
                if (m.range.first > idx) {
                    appendBareLinksAndStyles(
                        source.substring(idx, m.range.first),
                        linkColor,
                        codeBackground,
                        monoFamily
                    )
                }
                val label = m.groupValues[1]
                val rawUrl = m.groupValues[2]
                val href = when {
                    rawUrl.startsWith("www.", ignoreCase = true) -> "https://$rawUrl"
                    rawUrl.startsWith("mailto:", ignoreCase = true) -> rawUrl
                    rawUrl.contains("@") && !rawUrl.startsWith("http", ignoreCase = true) -> "mailto:$rawUrl"
                    else -> rawUrl
                }
                withLink(
                    LinkAnnotation.Url(
                        url = href,
                        styles = TextLinkStyles(
                            style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                        )
                    )
                ) {
                    append(label)
                }
                idx = m.range.last + 1
            }
            if (idx < source.length) {
                appendBareLinksAndStyles(
                    source.substring(idx),
                    linkColor,
                    codeBackground,
                    monoFamily
                )
            }
        }
    }

    private fun AnnotatedString.Builder.appendBareLinksAndStyles(
        segment: String,
        linkColor: Color,
        codeBackground: Color,
        monoFamily: FontFamily
    ) {
        var idx = 0
        for (m in bareUrlOrEmailRegex.findAll(segment)) {
            if (m.range.first > idx) {
                appendInlineMarkdown(segment.substring(idx, m.range.first), codeBackground, monoFamily)
            }
            var token = m.value
            var trailing = ""
            while (token.isNotEmpty()) {
                val last = token.last()
                val unbalancedCloseParen = last == ')' && token.count { it == ')' } > token.count { it == '(' }
                val unbalancedCloseBracket = last == ']' && token.count { it == ']' } > token.count { it == '[' }
                if (last in charArrayOf('.', ',', ';', ':', '!', '?') || unbalancedCloseParen || unbalancedCloseBracket) {
                    trailing = last + trailing
                    token = token.dropLast(1)
                } else {
                    break
                }
            }
            val href = when {
                token.startsWith("www.", ignoreCase = true) -> "https://$token"
                token.contains("@") && !token.startsWith("http", ignoreCase = true) -> "mailto:$token"
                else -> token
            }
            if (token.isNotEmpty()) {
                withLink(
                    LinkAnnotation.Url(
                        url = href,
                        styles = TextLinkStyles(
                            style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                        )
                    )
                ) {
                    append(token)
                }
            }
            if (trailing.isNotEmpty()) append(trailing)
            idx = m.range.last + 1
        }
        if (idx < segment.length) {
            appendInlineMarkdown(segment.substring(idx), codeBackground, monoFamily)
        }
    }

    private fun AnnotatedString.Builder.appendInlineMarkdown(
        text: String,
        codeBackground: Color,
        monoFamily: FontFamily
    ) {
        var idx = 0
        for (m in inlineStyleRegex.findAll(text)) {
            if (m.range.first > idx) {
                append(text.substring(idx, m.range.first))
            }
            when {
                m.groups[1] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(m.groupValues[1])
                }
                m.groups[2] != null -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                    append(m.groupValues[2])
                }
                m.groups[3] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(m.groupValues[3])
                }
                m.groups[4] != null -> withStyle(
                    SpanStyle(
                        fontFamily = monoFamily,
                        background = codeBackground
                    )
                ) {
                    append(m.groupValues[4])
                }
            }
            idx = m.range.last + 1
        }
        if (idx < text.length) {
            append(text.substring(idx))
        }
    }
}
