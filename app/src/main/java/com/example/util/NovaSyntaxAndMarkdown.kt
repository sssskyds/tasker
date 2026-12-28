package com.example.util

import android.util.Base64
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.model.NovaDocumentStats
import com.example.model.NovaLanguage
import com.example.ui.theme.NovaPalette
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.max
import kotlin.math.roundToInt

data class FindMatch(val start: Int, val end: Int)

sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class Paragraph(val text: String) : MarkdownBlock()
    data class CodeBlock(val code: String) : MarkdownBlock()
    data class BlockQuote(val blocks: List<MarkdownBlock>) : MarkdownBlock()
    data class ListBlock(val ordered: Boolean, val items: List<MarkdownListItem>) : MarkdownBlock()
    data class TableBlock(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock()
    data object HorizontalRule : MarkdownBlock()
}

data class MarkdownListItem(
    val text: String,
    val isTask: Boolean = false,
    val checked: Boolean = false
)

object NovaEngine {
    private val prettyJson = Json { prettyPrint = true }
    private val compactJson = Json { prettyPrint = false }

    private val KEYWORDS: Map<NovaLanguage, Set<String>> = mapOf(
        NovaLanguage.JAVASCRIPT to "var let const function return if else for while do switch case break continue new delete typeof instanceof in of class extends super this import export from default try catch finally throw yield async await static get set void with debugger".split(" ").toSet(),
        NovaLanguage.C to "auto break case char const continue default do double else enum extern float for goto if inline int long register restrict return short signed sizeof static struct switch typedef union unsigned void volatile while bool size_t".split(" ").toSet(),
        NovaLanguage.CPP to "auto break case char const continue default do double else enum extern float for goto if inline int long register return short signed sizeof static struct switch typedef union unsigned void volatile while bool class namespace template typename using new delete this friend operator public private protected virtual override final explicit mutable constexpr noexcept try catch throw static_cast dynamic_cast const_cast reinterpret_cast and or not".split(" ").toSet(),
        NovaLanguage.JAVA to "abstract assert boolean break byte case catch char class const continue default do double else enum extends final finally float for goto if implements import instanceof int interface long native new package private protected public return short static strictfp super switch synchronized this throw throws transient try var void volatile while record sealed permits yield String val fun object data".split(" ").toSet(),
        NovaLanguage.RUST to "as async await break const continue crate dyn else enum extern fn for if impl in let loop match mod move mut pub ref return self Self static struct super trait type unsafe use where while union i8 i16 i32 i64 i128 u8 u16 u32 u64 u128 f32 f64 usize isize bool char str String Vec Box Option Result".split(" ").toSet(),
        NovaLanguage.PYTHON to "def class return if elif else for while break continue pass import from as with lambda try except finally raise global nonlocal assert yield del in is not and or async await match case print self".split(" ").toSet(),
        NovaLanguage.SQL to "select from where and or not insert into values update set delete create table drop alter add column primary key foreign references join left right inner outer full cross on as order by group having limit offset distinct union all exists between like in is null default index view trigger begin commit rollback transaction case when then else end count sum avg min max".split(" ").toSet(),
        NovaLanguage.SHELL to "if then else elif fi for while until do done case esac function in echo exit return local export readonly cd source set unset shift trap read".split(" ").toSet(),
        NovaLanguage.BATCH to "echo set if else not exist defined errorlevel goto call for in do rem pause exit setlocal endlocal enabledelayedexpansion shift start cls title color pushd popd cd dir copy move del md mkdir rd rmdir type ren find findstr choice timeout equ neq lss leq gtr geq".split(" ").toSet()
    )

    private val LITERALS: Map<NovaLanguage, Set<String>> = mapOf(
        NovaLanguage.JAVASCRIPT to setOf("true", "false", "null", "undefined", "NaN", "Infinity"),
        NovaLanguage.C to setOf("true", "false", "NULL"),
        NovaLanguage.CPP to setOf("true", "false", "NULL", "nullptr"),
        NovaLanguage.JAVA to setOf("true", "false", "null"),
        NovaLanguage.RUST to setOf("true", "false", "None", "Some", "Ok", "Err"),
        NovaLanguage.PYTHON to setOf("True", "False", "None"),
        NovaLanguage.JSON to setOf("true", "false", "null"),
        NovaLanguage.SQL to setOf("null", "true", "false"),
        NovaLanguage.BATCH to setOf("nul", "NUL")
    )

    fun computeStats(text: String): NovaDocumentStats {
        val wordMatches = Regex("""[\w\u00C0-\uFFFF'-]+""").findAll(text).map { it.value }.toList()
        val words = wordMatches.size
        val chars = text.length
        val noSpaces = text.replace(Regex("\\s"), "").length
        val lines = if (text.isEmpty()) 0 else text.count { it == '\n' } + 1
        val paragraphs = text.split(Regex("\\n\\s*\\n")).count { it.isNotBlank() }
        val sentenceTerminators = Regex("""[.!?]+[\s$]""").findAll(text).count()
        val trailingSentence = if (text.isNotBlank() && Regex("""[^.!?\s][^.!?]*$""").containsMatchIn(text.trim())) 1 else 0
        val sentences = sentenceTerminators + trailingSentence
        val unique = wordMatches.map { it.lowercase() }.toSet().size
        val avgLen = if (words == 0) "0" else {
            val totalLen = wordMatches.sumOf { it.length }.toDouble()
            String.format("%.1f", totalLen / words)
        }
        val readMin = if (words == 0) 0 else max(1, (words / 200.0).roundToInt())
        return NovaDocumentStats(
            words = words,
            characters = chars,
            charsNoSpaces = noSpaces,
            lines = lines,
            paragraphs = paragraphs,
            sentences = sentences,
            uniqueWords = unique,
            avgWordLength = avgLen,
            readingMinutes = readMin
        )
    }

    fun findMatches(
        text: String,
        query: String,
        matchCase: Boolean,
        wholeWord: Boolean,
        useRegex: Boolean
    ): List<FindMatch> {
        if (query.isEmpty() || text.isEmpty()) return emptyList()
        val pattern = buildFindRegex(query, matchCase, wholeWord, useRegex) ?: return emptyList()
        val out = mutableListOf<FindMatch>()
        for (m in pattern.findAll(text)) {
            if (m.value.isNotEmpty()) {
                out.add(FindMatch(m.range.first, m.range.last + 1))
                if (out.size >= 5000) break
            }
        }
        return out
    }

    fun buildFindRegex(
        query: String,
        matchCase: Boolean,
        wholeWord: Boolean,
        useRegex: Boolean
    ): Regex? {
        if (query.isEmpty()) return null
        val core = if (useRegex) query else Regex.escape(query)
        val wrapped = if (wholeWord) "\\b(?:$core)\\b" else core
        val options = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
        return runCatching { Regex(wrapped, options) }.getOrNull()
    }

    fun highlightCode(
        text: String,
        language: NovaLanguage,
        palette: NovaPalette,
        matches: List<FindMatch> = emptyList(),
        activeMatchIndex: Int = -1
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(text)
        if (text.length <= 120_000) {
            when (language) {
                NovaLanguage.TEXT -> Unit
                NovaLanguage.MARKDOWN -> applyMarkdownHighlight(text, builder, palette)
                NovaLanguage.MERMAID -> applyMermaidHighlight(text, builder, palette)
                NovaLanguage.HTML, NovaLanguage.XML -> applyMarkupHighlight(text, builder, palette)
                NovaLanguage.CSS -> applyCssHighlight(text, builder, palette)
                else -> applyClikeHighlight(text, language, builder, palette)
            }
        }
        matches.forEachIndexed { idx, m ->
            if (m.start >= 0 && m.end <= text.length && m.start < m.end) {
                builder.addStyle(
                    SpanStyle(
                        background = if (idx == activeMatchIndex) palette.markActive else palette.mark
                    ),
                    m.start,
                    m.end
                )
            }
        }
        return builder.toAnnotatedString()
    }

    /** Moves the colours of [old] onto [newText], leaving only the edited part uncoloured. */
    fun carryHighlight(old: AnnotatedString, newText: String): AnnotatedString {
        if (old.text == newText) return old
        val oldText = old.text
        val shorter = minOf(oldText.length, newText.length)
        var prefix = 0
        while (prefix < shorter && oldText[prefix] == newText[prefix]) prefix++
        var suffix = 0
        while (suffix < shorter - prefix &&
            oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
        ) suffix++
        val oldTail = oldText.length - suffix
        val shift = newText.length - oldText.length
        val spans = old.spanStyles.mapNotNull { span ->
            val start = if (span.start < oldTail) minOf(span.start, prefix) else span.start + shift
            val end = if (span.end <= prefix) span.end else if (span.end >= oldTail) span.end + shift else prefix
            if (start < end) AnnotatedString.Range(span.item, start, end) else null
        }
        return AnnotatedString(newText, spans)
    }

    private fun applyMermaidHighlight(text: String, builder: AnnotatedString.Builder, p: NovaPalette) {
        val kw = Regex("""\b(graph|flowchart|sequenceDiagram|classDiagram|stateDiagram|stateDiagram-v2|erDiagram|gantt|pie|gitGraph|mindmap|timeline|subgraph|end|participant|actor|loop|alt|else|opt|par|and|rect|note|classDef|class|style|direction|TB|TD|BT|RL|LR)\b""")
        kw.findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokKey, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
        }
        Regex("""(-->|==>|-.->|---|===|--x|--o|<-->|:::)""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokPunc, fontWeight = FontWeight.Bold), m.range.first, m.range.last + 1)
        }
        Regex(""""[^"\n]*"|'[^'\n]*'""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokStr), m.range.first, m.range.last + 1)
        }
        Regex("""%%[^\n]*""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokCom, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
        }
    }

    private fun applyMarkdownHighlight(text: String, builder: AnnotatedString.Builder, p: NovaPalette) {
        val lines = text.split('\n')
        var offset = 0
        var inCodeFence = false
        for (line in lines) {
            val len = line.length
            when {
                Regex("""^\s*(```|~~~)""").containsMatchIn(line) -> {
                    builder.addStyle(SpanStyle(color = p.tokNum, background = p.surface2), offset, offset + len)
                    inCodeFence = !inCodeFence
                }
                inCodeFence -> {
                    builder.addStyle(SpanStyle(color = p.tokStr), offset, offset + len)
                }
                Regex("""^#{1,6}\s""").containsMatchIn(line) -> {
                    builder.addStyle(SpanStyle(color = p.tokFn, fontWeight = FontWeight.Bold), offset, offset + len)
                }
                Regex("""^ {0,3}(-{3,}|\*{3,}|_{3,})\s*$""").matches(line) -> {
                    builder.addStyle(SpanStyle(color = p.tokPunc), offset, offset + len)
                }
                Regex("""^\s*>""").containsMatchIn(line) -> {
                    builder.addStyle(SpanStyle(color = p.tokCom, fontStyle = FontStyle.Italic), offset, offset + len)
                }
                else -> {
                    val li = Regex("""^(\s*)([-*+]|\d+\.)(\s+)(\[[ xX]\]\s+)?""").find(line)
                    if (li != null) {
                        val bulletGroup = li.groups[2]!!
                        builder.addStyle(
                            SpanStyle(color = p.tokKey, fontWeight = FontWeight.Bold),
                            offset + bulletGroup.range.first,
                            offset + bulletGroup.range.last + 1
                        )
                        li.groups[4]?.let { taskGroup ->
                            builder.addStyle(
                                SpanStyle(color = p.tokLit, fontWeight = FontWeight.Bold),
                                offset + taskGroup.range.first,
                                offset + taskGroup.range.last + 1
                            )
                        }
                    }
                    Regex("""`[^`]+`""").findAll(line).forEach { m ->
                        builder.addStyle(
                            SpanStyle(color = p.tokNum, background = p.surface2),
                            offset + m.range.first,
                            offset + m.range.last + 1
                        )
                    }
                    Regex("""\*\*[^*]+\*\*""").findAll(line).forEach { m ->
                        builder.addStyle(
                            SpanStyle(fontWeight = FontWeight.Bold),
                            offset + m.range.first,
                            offset + m.range.last + 1
                        )
                    }
                    Regex("""\[([^\]]+)\]\(([^)]+)\)""").findAll(line).forEach { m ->
                        builder.addStyle(
                            SpanStyle(color = p.accentText, textDecoration = TextDecoration.Underline),
                            offset + m.range.first,
                            offset + m.range.last + 1
                        )
                    }
                }
            }
            offset += len + 1
        }
    }

    private fun applyMarkupHighlight(text: String, builder: AnnotatedString.Builder, p: NovaPalette) {
        Regex("""<!--[\s\S]*?-->""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokCom, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
        }
        Regex("""</?[!?]?[A-Za-z][\w:.-]*""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokTag, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
        }
        Regex(""""[^"]*"|'[^']*'""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokStr), m.range.first, m.range.last + 1)
        }
    }

    private fun applyCssHighlight(text: String, builder: AnnotatedString.Builder, p: NovaPalette) {
        Regex("""/\*[\s\S]*?\*/""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokCom, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
        }
        Regex(""""[^"]*"|'[^']*'""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokStr), m.range.first, m.range.last + 1)
        }
        Regex("""#[0-9a-fA-F]{3,8}\b""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokNum), m.range.first, m.range.last + 1)
        }
        Regex("""@[\w-]+|!important""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokKey), m.range.first, m.range.last + 1)
        }
        Regex("""([\w-]+)(?=\s*:)""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokAttr), m.range.first, m.range.last + 1)
        }
    }

    private fun applyClikeHighlight(
        text: String,
        language: NovaLanguage,
        builder: AnnotatedString.Builder,
        p: NovaPalette
    ) {
        val kw = KEYWORDS[if (language == NovaLanguage.JSON) NovaLanguage.JAVASCRIPT else language].orEmpty()
        val lit = LITERALS[language].orEmpty()
        val ci = language == NovaLanguage.SQL || language == NovaLanguage.BATCH

        // Identifiers, keywords, numbers
        Regex("""\b(0[xXbBoO][\da-fA-F]+|\d[\d_]*(\.\d+)?([eE][+-]?\d+)?)\b""").findAll(text).forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokNum), m.range.first, m.range.last + 1)
        }
        Regex("""\b[A-Za-z_$][\w$]*\b""").findAll(text).forEach { m ->
            val word = m.value
            val key = if (ci) word.lowercase() else word
            val after = text.drop(m.range.last + 1)
            when {
                key in kw -> builder.addStyle(SpanStyle(color = p.tokKey, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
                word in lit || key in lit -> builder.addStyle(SpanStyle(color = p.tokLit), m.range.first, m.range.last + 1)
                after.startsWith("(") || after.trimStart().startsWith("(") -> builder.addStyle(SpanStyle(color = p.tokFn), m.range.first, m.range.last + 1)
                !ci && word.first().isUpperCase() -> builder.addStyle(SpanStyle(color = p.tokTag), m.range.first, m.range.last + 1)
            }
        }

        // Strings (drawn over identifiers inside quotes)
        val strRegex = if (language == NovaLanguage.JSON) {
            Regex(""""(?:\\.|[^"\\])*"""")
        } else {
            Regex(""""(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`(?:\\.|[^`\\])*`""")
        }
        strRegex.findAll(text).forEach { m ->
            val isJsonKey = language == NovaLanguage.JSON && Regex("""^\s*:""").containsMatchIn(text.drop(m.range.last + 1))
            builder.addStyle(
                SpanStyle(color = if (isJsonKey) p.tokAttr else p.tokStr),
                m.range.first,
                m.range.last + 1
            )
        }

        // Comments (highest precedence)
        val lineCommentRegex = when (language) {
            NovaLanguage.PYTHON, NovaLanguage.SHELL -> Regex("""#[^\n]*""")
            NovaLanguage.SQL -> Regex("""--[^\n]*""")
            NovaLanguage.BATCH -> Regex("""(?im)^(?:\s*)(?:rem\b|::)[^\n]*""")
            NovaLanguage.JSON -> null
            else -> Regex("""//[^\n]*""")
        }
        lineCommentRegex?.findAll(text)?.forEach { m ->
            builder.addStyle(SpanStyle(color = p.tokCom, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
        }
        if (language !in setOf(NovaLanguage.PYTHON, NovaLanguage.SHELL, NovaLanguage.JSON, NovaLanguage.BATCH)) {
            Regex("""/\*[\s\S]*?\*/""").findAll(text).forEach { m ->
                builder.addStyle(SpanStyle(color = p.tokCom, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
            }
        }
    }

    fun parseMarkdownBlocks(src: String): List<MarkdownBlock> {
        val lines = src.split('\n')
        val out = mutableListOf<MarkdownBlock>()
        var i = 0
        val para = mutableListOf<String>()

        fun flushPara() {
            if (para.isNotEmpty()) {
                out.add(MarkdownBlock.Paragraph(para.joinToString(" ")))
                para.clear()
            }
        }

        while (i < lines.size) {
            val line = lines[i]
            if (Regex("""^\s*(```|~~~)""").containsMatchIn(line)) {
                flushPara()
                val buf = mutableListOf<String>()
                i++
                while (i < lines.size && !Regex("""^\s*(```|~~~)""").containsMatchIn(lines[i])) {
                    buf.add(lines[i++])
                }
                i++
                out.add(MarkdownBlock.CodeBlock(buf.joinToString("\n")))
                continue
            }
            val h = Regex("""^(#{1,6})\s+(.*)$""").find(line)
            if (h != null) {
                flushPara()
                val title = h.groupValues[2].replace(Regex("""\s#+\s*$"""), "")
                out.add(MarkdownBlock.Heading(h.groupValues[1].length, title))
                i++
                continue
            }
            if (Regex("""^ {0,3}(-{3,}|\*{3,}|_{3,})\s*$""").matches(line)) {
                flushPara()
                out.add(MarkdownBlock.HorizontalRule)
                i++
                continue
            }
            if (Regex("""^\s*>""").containsMatchIn(line)) {
                flushPara()
                val buf = mutableListOf<String>()
                while (i < lines.size && Regex("""^\s*>""").containsMatchIn(lines[i])) {
                    buf.add(lines[i++].replace(Regex("""^\s*>\s?"""), ""))
                }
                out.add(MarkdownBlock.BlockQuote(parseMarkdownBlocks(buf.joinToString("\n"))))
                continue
            }
            val li = Regex("""^\s*([-*+]|\d+\.)\s+""").find(line)
            if (li != null) {
                flushPara()
                val ordered = li.groupValues[1].any { it.isDigit() }
                val items = mutableListOf<MarkdownListItem>()
                while (i < lines.size) {
                    val m = Regex("""^\s*([-*+]|\d+\.)\s+(.*)$""").find(lines[i]) ?: break
                    val body = m.groupValues[2]
                    val task = Regex("""^\[([ xX])\]\s+(.*)$""").find(body)
                    if (task != null) {
                        items.add(
                            MarkdownListItem(
                                text = task.groupValues[2],
                                isTask = true,
                                checked = task.groupValues[1] != " "
                            )
                        )
                    } else {
                        items.add(MarkdownListItem(text = body))
                    }
                    i++
                }
                out.add(MarkdownBlock.ListBlock(ordered, items))
                continue
            }
            if ('|' in line && i + 1 < lines.size && Regex("""^\s*\|?[\s:|-]+\|[\s:|-]*$""").matches(lines[i + 1])) {
                flushPara()
                fun splitCells(raw: String): List<String> =
                    raw.replace(Regex("""^\s*\|"""), "")
                        .replace(Regex("""\|\s*$"""), "")
                        .split('|')
                        .map { it.trim() }
                val head = splitCells(line)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && '|' in lines[i] && lines[i].isNotBlank()) {
                    rows.add(splitCells(lines[i++]))
                }
                out.add(MarkdownBlock.TableBlock(head, rows))
                continue
            }
            if (line.isBlank()) {
                flushPara()
                i++
                continue
            }
            para.add(line)
            i++
        }
        flushPara()
        return out
    }

    // ---- Text & Line Transformations (matching NovaPad Tools menu) ----
    fun titleCase(s: String): String =
        Regex("""[\w\u00C0-\uFFFF'-]+""").replace(s) { m ->
            val w = m.value
            w.first().uppercaseChar() + w.drop(1).lowercase()
        }

    fun sentenceCase(s: String): String =
        Regex("""(^\s*[a-z\u00C0-\uFFFF])|([.!?]\s+[a-z\u00C0-\uFFFF])""").replace(s.lowercase()) { m ->
            m.value.uppercase()
        }

    fun formatJson(s: String, pretty: Boolean): Result<String> = runCatching {
        val el = Json.parseToJsonElement(s)
        if (pretty) prettyJson.encodeToString(el) else compactJson.encodeToString(el)
    }

    fun base64Encode(s: String): String =
        Base64.encodeToString(s.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    fun base64Decode(s: String): Result<String> = runCatching {
        String(Base64.decode(s.trim(), Base64.DEFAULT), Charsets.UTF_8)
    }

    fun urlEncode(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun urlDecode(s: String): Result<String> = runCatching {
        URLDecoder.decode(s, "UTF-8")
    }

    fun currentDateTimeString(): String =
        LocalDateTime.now().format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))

    fun toggleLineComment(text: String, language: NovaLanguage): String {
        val p = language.commentPrefix
        val wrap = p == "/*" || p == "<!--"
        val close = if (p == "/*") " */" else " -->"
        val lines = text.split('\n')
        val nonBlank = lines.filter { it.isNotBlank() }
        val allCommented = nonBlank.isNotEmpty() && nonBlank.all { it.trimStart().startsWith(p) }
        return lines.joinToString("\n") { line ->
            if (line.isBlank()) line
            else if (allCommented) {
                var r = line.replaceFirst(Regex("""^(\s*)${Regex.escape(p)}\s?"""), "$1")
                if (wrap) r = r.replace(Regex("""\s?(\*/|-->)\s*$"""), "")
                r
            } else {
                line.replaceFirst(Regex("""^(\s*)"""), "$1$p ") + if (wrap) close else ""
            }
        }
    }

    fun detectLanguageFromPaste(txt: String): NovaLanguage? {
        val s = txt.take(5000)
        return when {
            Regex("""^\s*<\?xml""", RegexOption.IGNORE_CASE).containsMatchIn(s) -> NovaLanguage.XML
            Regex("""<!doctype html|<html[\s>]""", RegexOption.IGNORE_CASE).containsMatchIn(s) -> NovaLanguage.HTML
            Regex("""^\s*@echo off""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)).containsMatchIn(s) -> NovaLanguage.BATCH
            Regex("""^#!\s*\S*\b(bash|sh|zsh)\b""", RegexOption.MULTILINE).containsMatchIn(s) -> NovaLanguage.SHELL
            Regex("""^#!\s*\S*python""", RegexOption.MULTILINE).containsMatchIn(s) -> NovaLanguage.PYTHON
            Regex("""^\s*#include\s*[<"]""", RegexOption.MULTILINE).containsMatchIn(s) -> {
                if (Regex("""\b(std::|template\s*<|namespace\s+\w|class\s+\w)""").containsMatchIn(s)) NovaLanguage.CPP else NovaLanguage.C
            }
            Regex("""\bfn\s+\w+\s*\(""").containsMatchIn(s) && Regex("""\blet\s+(mut\s+)?\w+""").containsMatchIn(s) -> NovaLanguage.RUST
            Regex("""^\s*(public|private|protected)\s+(final\s+|abstract\s+)?class\s+\w""", RegexOption.MULTILINE).containsMatchIn(s) -> NovaLanguage.JAVA
            Regex("""^\s*(def|class)\s+\w+.*:""", RegexOption.MULTILINE).containsMatchIn(s) -> NovaLanguage.PYTHON
            Regex("""^\s*select\b[\s\S]{0,400}?\bfrom\b""", RegexOption.IGNORE_CASE).containsMatchIn(s) -> NovaLanguage.SQL
            Regex("""^\s*[\[{]""").containsMatchIn(s) && runCatching { Json.parseToJsonElement(txt) }.isSuccess -> NovaLanguage.JSON
            Regex("""\b(function\s+\w*\s*\(|const\s+\w+\s*=|=>|console\.log)""").containsMatchIn(s) -> NovaLanguage.JAVASCRIPT
            else -> null
        }
    }
}
