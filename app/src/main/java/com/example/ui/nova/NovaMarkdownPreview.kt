package com.example.ui.nova

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.NovaLanguage
import com.example.ui.theme.NovaPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * NovaPad v3.1.1 Markdown Studio Preview (Android WebView) + Full Studio HTML & DOCX Exporter.
 *
 * - Off-thread Markdown-to-HTML rendering (Dispatchers.Default) for 60 FPS smoothness.
 * - Interactive clickable checklist checkboxes bridged back to the editor via @JavascriptInterface.
 * - Full OOXML (.docx) exporter with real Word tables, callout boxes, bold/italic/code/highlight/
 *   sup/sub runs, Unicode LaTeX math, resolved [TOC], footnotes, checklists, and <details>.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun NovaMarkdownPreview(
    source: String,
    palette: NovaPalette,
    language: NovaLanguage = NovaLanguage.MARKDOWN,
    onToggleTaskLine: ((Int, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val latestToggle by rememberUpdatedState(onToggleTaskLine)

    val htmlDoc by produceState<String?>(initialValue = null, source, palette, language) {
        if (value != null) delay(120L)
        value = withContext(Dispatchers.Default) {
            NovaStudioExporter.buildStudioHtml(
                title = "Preview",
                source = source,
                language = language,
                palette = palette,
                forPrint = false
            )
        }
    }

    val bgArgb = palette.bg.toArgb()
    val scrollToRestore = remember { intArrayOf(0) }

    AndroidView(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg),
        factory = { ctx ->
            val mainHandler = Handler(Looper.getMainLooper())
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                setBackgroundColor(bgArgb)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.builtInZoomControls = false
                settings.displayZoomControls = false
                settings.loadsImagesAutomatically = true
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun toggleTask(lineIndex: Int, checked: Boolean) {
                            mainHandler.post {
                                // The page already shows the new tick, so the matching document needs no reload
                                (tag as? String)?.let { tag = NovaStudioExporter.withTaskToggled(it, lineIndex, checked) }
                                latestToggle?.invoke(lineIndex, checked)
                            }
                        }
                    },
                    "NovaBridge"
                )
                webViewClient = object : WebViewClient() {
                    override fun onPageCommitVisible(view: WebView, url: String) = restoreScroll(view)

                    override fun onPageFinished(view: WebView, url: String) = restoreScroll(view)

                    private fun restoreScroll(view: WebView) {
                        if (scrollToRestore[0] > 0) view.scrollTo(0, scrollToRestore[0])
                    }

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val url = request.url?.toString().orEmpty()
                        if (url.startsWith("https://novapad.local/") || url.startsWith("#")) {
                            return false
                        }
                        if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mailto:")) {
                            runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                            return true
                        }
                        return true
                    }
                }
            }
        },
        update = { webView ->
            webView.setBackgroundColor(bgArgb)
            val doc = htmlDoc
            if (doc != null && webView.tag != doc) {
                if (webView.tag != null) scrollToRestore[0] = webView.scrollY
                webView.tag = doc
                webView.loadDataWithBaseURL("https://novapad.local/", doc, "text/html", "UTF-8", null)
            }
        },
        onRelease = { webView ->
            webView.removeJavascriptInterface("NovaBridge")
            webView.stopLoading()
            webView.destroy()
        }
    )
}

object NovaStudioExporter {
    private data class SrcLine(val text: String, val origIdx: Int)

    private val RE_FM_ROW = Regex("""^\s*([\w.-]+)\s*:\s*(.*)$""")
    private val RE_FN_DEF = Regex("""^\[\^([^\]]+)]:\s*(.*)$""")
    private val RE_FENCE_OPEN = Regex("""^\s*(`{3,}|~{3,})\s*([^\n]*)$""")
    private val RE_FENCE_CLOSE = Regex("""^\s*(`{3,}|~{3,})\s*$""")
    private val RE_SUMMARY = Regex("""^\s*<summary>(.*?)</summary>\s*$""", RegexOption.IGNORE_CASE)
    private val RE_HEADING = Regex("""^(#{1,6})\s+(.*)$""")
    private val RE_HR = Regex("""^(-{3,}|\*{3,}|_{3,})$""")
    private val RE_CALLOUT = Regex("""^\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]$""", RegexOption.IGNORE_CASE)
    private val RE_TABLE_SEP = Regex("""^\s*\|?[\s:|-]+\|[\s:|-]*$""")
    private val RE_LIST_ITEM = Regex("""^(\s*)([-*+]|\d+\.)\s+(.*)$""")
    private val RE_TASK_ITEM = Regex("""^\[([ xX])]\s+(.*)$""")
    private val RE_BLOCK_START = Regex("""^(#{1,6}\s|>|```|~~~|\$\$|\s*([-*+]|\d+\.)\s+|<details\b)""", RegexOption.IGNORE_CASE)
    private val RE_SLUG = Regex("""[^a-z0-9]+""")

    private val RE_INLINE_CODE = Regex("""`([^`]+)`""")
    private val RE_INLINE_DISPLAY_MATH = Regex("""\$\$([^\n$]+?)\$\$""")
    // As in Pandoc: no space inside the dollar signs and no digit after them, so "$5 and $10" is text
    private const val INLINE_MATH = """(?<!\$)\$(?![\s$])([^$\n]*?[^\s$])\$(?![\d$])"""
    private val RE_INLINE_MATH = Regex(INLINE_MATH)
    private val RE_KBD = Regex("""&lt;kbd&gt;([^&<]+)&lt;/kbd&gt;""", RegexOption.IGNORE_CASE)
    private val RE_HIGHLIGHT = Regex("""==([^=\n]+)==""")
    private val RE_STRIKE = Regex("""~~([^~]+)~~""")
    private val RE_BOLD_ITALIC = Regex("""\*\*\*([^*]+)\*\*\*""")
    private val RE_BOLD = Regex("""\*\*([^*]+)\*\*""")
    private val RE_ITALIC = Regex("""(?<!\w)\*([^*\s][^*]*)\*""")
    private val RE_SUP = Regex("""\^([^^\s]+)\^""")
    private val RE_SUB = Regex("""(?<!~)~([^~\s]+)~(?!~)""")
    private val RE_LINK = Regex("""\[([^\]]+)]\((https?://[^)\s]+|mailto:[^)\s]+|#[^)\s]+)\)""")
    private val RE_WEB_LINK = Regex("""(https?://|mailto:)\S+""", RegexOption.IGNORE_CASE)
    private val RE_FN_REF = Regex("""\[\^([^\]]+)]""")
    private val RE_CODE_PH = Regex("""\u0000(\d+)\u0000""")
    private val RE_MATH_PH = Regex("""\u0001(\d+)\u0001""")
    private val RE_LINK_PH = Regex("""\u0002(\d+)\u0002""")
    private val RE_CONTROL = Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F\uFFFE\uFFFF]""")
    private val RE_TASK_LINE = Regex("""^(\s*(?:[-*+]|\d+\.)\s+)\[[ xX]](?=\s)""")
    private val RE_LATEX_COMMAND = Regex("""\\([A-Za-z]+|[,;])""")

    private val EMOJIS = mapOf(
        ":zap:" to "\u26A1",
        ":rocket:" to "\uD83D\uDE80",
        ":check:" to "\u2705",
        ":white_check_mark:" to "\u2705",
        ":bulb:" to "\uD83D\uDCA1",
        ":warning:" to "\u26A0\uFE0F",
        ":fire:" to "\uD83D\uDD25",
        ":sparkles:" to "\u2728",
        ":star:" to "\u2B50",
        ":memo:" to "\uD83D\uDCDD",
        ":bug:" to "\uD83D\uDC1B",
        ":tada:" to "\uD83C\uDF89"
    )

    private fun replaceEmojis(input: String): String {
        var s = input
        EMOJIS.forEach { (k, v) -> if (s.contains(k, ignoreCase = true)) s = s.replace(k, v, ignoreCase = true) }
        return s
    }

    private fun Color.toCssHex(): String = String.format("#%06X", 0xFFFFFF and this.toArgb())

    private fun escHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun unescHtml(s: String): String = s
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")

    /** Sets the checkbox on one line of a note, or returns the note unchanged if that line has none. */
    fun toggleTaskLine(source: String, lineIndex: Int, checked: Boolean): String {
        val lines = source.replace("\r\n", "\n").replace("\r", "\n").split('\n').toMutableList()
        val line = lines.getOrNull(lineIndex) ?: return source
        val match = RE_TASK_LINE.find(line) ?: return source
        lines[lineIndex] = match.groupValues[1] + (if (checked) "[x]" else "[ ]") + line.substring(match.range.last + 1)
        return lines.joinToString("\n")
    }

    private fun taskInput(lineIndex: Int, checked: Boolean): String =
        "<input type=\"checkbox\" class=\"md-task\"${if (checked) " checked" else ""}" +
            " onchange=\"if(window.NovaBridge)window.NovaBridge.toggleTask($lineIndex,this.checked)\">"

    /** The preview document as it looks after the user ticked or unticked a box in it. */
    fun withTaskToggled(doc: String, lineIndex: Int, checked: Boolean): String =
        doc.replace(taskInput(lineIndex, !checked), taskInput(lineIndex, checked))

    // Control characters are not allowed in XML at all; Word would refuse the file
    private fun escXml(s: String): String = RE_CONTROL.replace(s, "")
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun isDarkColor(c: Color): Boolean {
        val argb = c.toArgb()
        val lum = 0.299 * AndroidColor.red(argb) + 0.587 * AndroidColor.green(argb) + 0.114 * AndroidColor.blue(argb)
        return lum < 128.0
    }

    fun buildStudioHtml(
        title: String,
        source: String,
        language: NovaLanguage = NovaLanguage.MARKDOWN,
        palette: NovaPalette? = null,
        forPrint: Boolean = false
    ): String {
        val bg = if (forPrint || palette == null) "#FFFFFF" else palette.bg.toCssHex()
        val surface = if (forPrint || palette == null) "#F8F9FB" else palette.surface.toCssHex()
        val surface2 = if (forPrint || palette == null) "#EEF0F4" else palette.surface2.toCssHex()
        val border = if (forPrint || palette == null) "#E2E6EC" else palette.border.toCssHex()
        val text = if (forPrint || palette == null) "#1E242B" else palette.text.toCssHex()
        val muted = if (forPrint || palette == null) "#64707D" else palette.muted.toCssHex()
        val accent = if (forPrint || palette == null) "#0E7490" else palette.accentText.toCssHex()
        val dark = !forPrint && palette != null && isDarkColor(palette.bg)

        val effectiveSource = when (language) {
            NovaLanguage.MERMAID -> "```mermaid\n$source\n```"
            NovaLanguage.MARKDOWN, NovaLanguage.TEXT -> source
            else -> "```${language.id}\n$source\n```"
        }
        val interactive = !forPrint && (language == NovaLanguage.MARKDOWN || language == NovaLanguage.TEXT)
        val bodyHtml = renderMarkdownToHtml(effectiveSource, interactive = interactive)
        val hasMath = bodyHtml.contains("data-tex=\"")
        val hasMermaid = bodyHtml.contains("class=\"mermaid\"")
        val mTheme = if (dark) "dark" else "default"

        val asyncEnhancer = if (hasMath || hasMermaid) {
            """
            <script>
            (function(){
              // Printing waits until this is back to 0, so that diagrams and maths are drawn
              window.novaPending = ${listOf(hasMath, hasMermaid).count { it }};
              function done(){ window.novaPending--; }
              function loadScript(src, onload){
                var s = document.createElement('script');
                s.src = src; s.async = true; s.onload = onload; s.onerror = done;
                document.body.appendChild(s);
              }
              ${if (hasMath) """
              var lk = document.createElement('link');
              lk.rel = 'stylesheet';
              lk.href = 'https://cdn.jsdelivr.net/npm/katex@0.16.11/dist/katex.min.css';
              document.head.appendChild(lk);
              loadScript('https://cdn.jsdelivr.net/npm/katex@0.16.11/dist/katex.min.js', function(){
                if (!window.katex) return done();
                document.querySelectorAll('.math[data-tex]').forEach(function(el){
                  try { katex.render(el.dataset.tex, el, { displayMode: el.dataset.disp === '1', throwOnError: false, strict: false }); } catch(_) {}
                });
                (document.fonts ? document.fonts.ready : Promise.resolve()).then(done, done);
              });
              """ else ""}
              ${if (hasMermaid) """
              loadScript('https://cdn.jsdelivr.net/npm/mermaid@11/dist/mermaid.min.js', function(){
                if (!window.mermaid) return done();
                try {
                  mermaid.initialize({ securityLevel: 'strict', startOnLoad: false, theme: '$mTheme' });
                  mermaid.run({ querySelector: '.mermaid' }).then(done, done);
                } catch(_) { done(); }
              });
              """ else ""}
            })();
            </script>
            """.trimIndent()
        } else ""

        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>${escHtml(title)}</title>
<style>
  * { box-sizing: border-box; }
  body {
    margin: 0; padding: 16px 18px 64px;
    background: $bg; color: $text;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    font-size: 15px; line-height: 1.65; word-wrap: break-word; overflow-wrap: anywhere;
  }
  h1,h2,h3,h4,h5,h6 { margin: 1.05em 0 .42em; line-height: 1.25; }
  h1 { font-size: 1.68em; border-bottom: 1px solid $border; padding-bottom: .22em; }
  h2 { font-size: 1.35em; border-bottom: 1px solid $border; padding-bottom: .18em; }
  h3 { font-size: 1.12em; }
  p { margin: .5em 0; }
  ul,ol { margin: .5em 0; padding-left: 1.45em; }
  li { margin: .26em 0; }
  li.task-item { list-style: none; margin-left: -1.1em; display: flex; align-items: flex-start; gap: 8px; }
  input[type=checkbox].md-task { width: 18px; height: 18px; margin-top: 3px; accent-color: $accent; flex-shrink: 0; cursor: pointer; }
  code { font-family: ui-monospace, Menlo, Consolas, monospace; font-size: .86em; background: $surface2; padding: 1.5px 5px; border-radius: 4px; }
  pre { background: $surface; border: 1px solid $border; border-radius: 8px; padding: 11px 13px; overflow-x: auto; margin: .7em 0; }
  pre code { background: none; padding: 0; font-size: .84em; white-space: pre-wrap; word-break: break-word; }
  blockquote { border-left: 3px solid $accent; padding: 2px 0 2px 13px; color: $muted; margin: .7em 0; }
  hr { border: none; border-top: 1px solid $border; margin: 1.15em 0; }
  a { color: $accent; }
  .tbl-wrap { width: 100%; overflow-x: auto; margin: .75em 0; }
  table { border-collapse: collapse; width: 100%; min-width: 260px; }
  th,td { border: 1px solid $border; padding: 6px 9px; text-align: left; font-size: .9em; vertical-align: top; }
  th { background: $surface; font-weight: 600; }
  mark.md-hl { background: rgba(245,158,11,.35); color: inherit; padding: 0 3px; border-radius: 3px; }
  kbd { font-size: .8em; background: $surface2; border: 1px solid $border; border-radius: 4px; padding: 1px 5px; }
  details { border: 1px solid $border; border-radius: 8px; padding: 8px 12px; margin: .7em 0; background: $surface; }
  summary { font-weight: 600; cursor: pointer; }
  .md-fm { background: $surface; border: 1px solid $border; border-radius: 8px; padding: 8px 12px; margin-bottom: 1em; font-size: 12.5px; }
  .md-fm-row { display: flex; gap: 8px; padding: 2px 0; border-bottom: 1px dashed $border; }
  .md-fm-row:last-child { border-bottom: none; }
  .md-fm-k { font-weight: 600; color: $accent; min-width: 82px; font-family: ui-monospace, monospace; }
  .md-toc { background: $surface; border: 1px solid $border; border-radius: 8px; padding: 10px 14px; margin: .75em 0; font-size: .9em; }
  .md-toc-title { font-size: .78em; font-weight: 700; text-transform: uppercase; letter-spacing: .06em; color: $muted; margin-bottom: 5px; }
  .callout { border-radius: 8px; padding: 10px 13px; margin: .8em 0; border: 1px solid $border; border-left: 4px solid $accent; background: $surface; }
  .callout-title { font-size: .78em; font-weight: 700; letter-spacing: .06em; margin-bottom: 4px; color: $accent; }
  .callout-note { border-left-color: #3B82F6; } .callout-note .callout-title { color: #3B82F6; }
  .callout-tip { border-left-color: #15803D; } .callout-tip .callout-title { color: #15803D; }
  .callout-important { border-left-color: #8B5CF6; } .callout-important .callout-title { color: #8B5CF6; }
  .callout-warning { border-left-color: #C2410C; } .callout-warning .callout-title { color: #C2410C; }
  .callout-caution { border-left-color: #DC2626; } .callout-caution .callout-title { color: #DC2626; }
  .math { font-family: Georgia, serif; }
  .math-display { display: block; text-align: center; margin: .75em 0; font-size: 1.08em; overflow-x: auto; padding: 4px 0; }
  .mermaid { background: $surface; border: 1px solid $border; border-radius: 8px; padding: 12px; margin: .7em 0; text-align: center; overflow-x: auto; }
  .mermaid svg { max-width: 100%; height: auto; }
  .md-fn-sec { margin-top: 1.4em; padding-top: .7em; border-top: 1px solid $border; font-size: .88em; color: $muted; }
</style>
</head>
<body>
${bodyHtml.ifBlank { "<p style='color:$muted'>Nothing to preview yet.</p>" }}
$asyncEnhancer
</body>
</html>
        """.trimIndent()
    }

    private fun renderInline(raw: String, footnotes: Map<String, String>): String {
        var s = escHtml(RE_CONTROL.replace(raw, ""))
        val codes = mutableListOf<String>()
        s = RE_INLINE_CODE.replace(s) { m ->
            codes.add(m.groupValues[1])
            "\u0000${codes.size - 1}\u0000"
        }
        // Set link addresses aside so that no other formatting can end up inside them
        val links = mutableListOf<String>()
        s = RE_LINK.replace(s) { m ->
            links.add(m.groupValues[2])
            "\u0002${links.size - 1}\u0002${m.groupValues[1]}\u0003"
        }
        val maths = mutableListOf<String>()
        s = RE_INLINE_DISPLAY_MATH.replace(s) { m ->
            val tex = unescHtml(m.groupValues[1]).trim()
            maths.add("<span class=\"math math-display\" data-tex=\"${escHtml(tex)}\" data-disp=\"1\">${escHtml(latexToUnicode(tex))}</span>")
            "\u0001${maths.size - 1}\u0001"
        }
        s = RE_INLINE_MATH.replace(s) { m ->
            val tex = unescHtml(m.groupValues[1]).trim()
            maths.add("<span class=\"math\" data-tex=\"${escHtml(tex)}\" data-disp=\"0\">${escHtml(latexToUnicode(tex))}</span>")
            "\u0001${maths.size - 1}\u0001"
        }
        s = RE_KBD.replace(s, "<kbd>$1</kbd>")
        s = RE_HIGHLIGHT.replace(s, "<mark class=\"md-hl\">$1</mark>")
        s = RE_STRIKE.replace(s, "<del>$1</del>")
        s = RE_BOLD_ITALIC.replace(s, "<strong><em>$1</em></strong>")
        s = RE_BOLD.replace(s, "<strong>$1</strong>")
        s = RE_ITALIC.replace(s, "<em>$1</em>")
        s = RE_SUP.replace(s, "<sup>$1</sup>")
        s = RE_SUB.replace(s, "<sub>$1</sub>")
        if (footnotes.isNotEmpty()) {
            s = RE_FN_REF.replace(s) { m ->
                val id = m.groupValues[1]
                if (footnotes.containsKey(id)) "<sup><a href=\"#fn-$id\">[$id]</a></sup>" else m.value
            }
        }
        s = replaceEmojis(s)
        if (codes.isNotEmpty()) {
            s = RE_CODE_PH.replace(s) { "<code>${codes[it.groupValues[1].toInt()]}</code>" }
        }
        if (maths.isNotEmpty()) {
            s = RE_MATH_PH.replace(s) { maths[it.groupValues[1].toInt()] }
        }
        if (links.isNotEmpty()) {
            s = RE_LINK_PH.replace(s) { "<a href=\"${links[it.groupValues[1].toInt()]}\">" }.replace("\u0003", "</a>")
        }
        return s
    }

    private fun splitTableRow(r: String): List<String> =
        r.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

    private fun renderMarkdownToHtml(src: String, depth: Int = 0, interactive: Boolean = true): String {
        if (depth > 4) return "<p>${escHtml(src)}</p>"
        val rawLines = src.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val out = StringBuilder(src.length + 256)
        var startIdx = 0
        if (depth == 0 && rawLines.size >= 3 && rawLines[0].trim() == "---") {
            val endIdx = rawLines.drop(1).indexOfFirst { it.trim() == "---" || it.trim() == "..." }
            if (endIdx > 0) {
                out.append("<div class=\"md-fm\">")
                for (k in 1..endIdx) {
                    val m = RE_FM_ROW.matchEntire(rawLines[k])
                    if (m != null) {
                        out.append("<div class=\"md-fm-row\"><span class=\"md-fm-k\">${escHtml(m.groupValues[1])}</span><span>${escHtml(m.groupValues[2])}</span></div>")
                    }
                }
                out.append("</div>\n")
                startIdx = endIdx + 2
            }
        }

        val footnotes = LinkedHashMap<String, String>()
        val lines = ArrayList<SrcLine>(rawLines.size)
        for (k in startIdx until rawLines.size) {
            val l = rawLines[k]
            val fn = if (depth == 0) RE_FN_DEF.matchEntire(l) else null
            if (fn != null) {
                // Escaped here because the name is written into id and href attributes
                footnotes[escHtml(fn.groupValues[1])] = fn.groupValues[2]
            } else {
                lines.add(SrcLine(l, k))
            }
        }

        val headings = mutableListOf<Pair<Int, String>>()
        var hasToc = false
        var i = 0
        while (i < lines.size) {
            val iterStart = i
            val cur = lines[i]
            val l = cur.text
            val trimmed = l.trim()
            if (trimmed.isEmpty()) {
                i++
                continue
            }
            if (trimmed.equals("[TOC]", ignoreCase = true)) {
                hasToc = true
                out.append("<!--MD_TOC-->\n")
                i++
                continue
            }
            if (trimmed.startsWith("$$")) {
                if (trimmed.length > 4 && trimmed.endsWith("$$")) {
                    val tex = trimmed.substring(2, trimmed.length - 2).trim()
                    out.append("<div class=\"math math-display\" data-tex=\"${escHtml(tex)}\" data-disp=\"1\">${escHtml(latexToUnicode(tex))}</div>\n")
                    i++
                    continue
                }
                i++
                val buf = mutableListOf<String>()
                while (i < lines.size && !lines[i].text.trim().endsWith("$$")) {
                    buf.add(lines[i++].text)
                }
                if (i < lines.size) {
                    val endLine = lines[i++].text.trim()
                    if (endLine.length > 2) buf.add(endLine.removeSuffix("$$"))
                }
                val tex = buf.joinToString("\n").trim()
                out.append("<div class=\"math math-display\" data-tex=\"${escHtml(tex)}\" data-disp=\"1\">${escHtml(latexToUnicode(tex))}</div>\n")
                continue
            }
            val fence = RE_FENCE_OPEN.matchEntire(l)
            if (fence != null) {
                val lang = fence.groupValues[2].trim().lowercase().substringBefore(' ')
                i++
                val buf = mutableListOf<String>()
                while (i < lines.size && !RE_FENCE_CLOSE.matches(lines[i].text)) {
                    buf.add(lines[i++].text)
                }
                if (i < lines.size) i++
                val code = buf.joinToString("\n")
                if (lang == "mermaid" || lang == "mmd") {
                    out.append("<div class=\"mermaid\">${escHtml(code)}</div>\n")
                } else {
                    out.append("<pre><code>${escHtml(code)}</code></pre>\n")
                }
                continue
            }
            if (trimmed.startsWith("<details", ignoreCase = true)) {
                i++
                var summary = "Details"
                val inner = mutableListOf<String>()
                while (i < lines.size && !lines[i].text.trim().equals("</details>", ignoreCase = true)) {
                    val sm = RE_SUMMARY.matchEntire(lines[i].text)
                    if (sm != null) summary = sm.groupValues[1] else inner.add(lines[i].text)
                    i++
                }
                if (i < lines.size) i++
                out.append("<details><summary>${renderInline(summary, footnotes)}</summary>${renderMarkdownToHtml(inner.joinToString("\n"), depth + 1, interactive = false)}</details>\n")
                continue
            }
            val hm = RE_HEADING.matchEntire(trimmed)
            if (hm != null) {
                val lvl = hm.groupValues[1].length
                val txt = hm.groupValues[2]
                headings.add(lvl to txt)
                val slug = txt.lowercase().replace(RE_SLUG, "-").trim('-')
                out.append("<h$lvl id=\"$slug\">${renderInline(txt, footnotes)}</h$lvl>\n")
                i++
                continue
            }
            if (RE_HR.matches(trimmed)) {
                out.append("<hr>\n")
                i++
                continue
            }
            if (trimmed.startsWith(">")) {
                val bq = mutableListOf<String>()
                while (i < lines.size && lines[i].text.trim().startsWith(">")) {
                    bq.add(lines[i++].text.trim().removePrefix(">").trimStart())
                }
                val cm = bq.firstOrNull()?.let { RE_CALLOUT.matchEntire(it) }
                if (cm != null) {
                    val kind = cm.groupValues[1].uppercase()
                    out.append("<div class=\"callout callout-${kind.lowercase()}\"><div class=\"callout-title\">$kind</div>")
                    out.append(renderMarkdownToHtml(bq.drop(1).joinToString("\n"), depth + 1, interactive = false))
                    out.append("</div>\n")
                } else {
                    out.append("<blockquote>${renderMarkdownToHtml(bq.joinToString("\n"), depth + 1, interactive = false)}</blockquote>\n")
                }
                continue
            }
            if (l.contains('|') && i + 1 < lines.size && RE_TABLE_SEP.matches(lines[i + 1].text)) {
                val head = splitTableRow(l)
                val aligns = splitTableRow(lines[i + 1].text).map { c ->
                    when {
                        c.startsWith(":") && c.endsWith(":") -> "center"
                        c.endsWith(":") -> "right"
                        else -> "left"
                    }
                }
                i += 2
                out.append("<div class=\"tbl-wrap\"><table><thead><tr>")
                head.forEachIndexed { ci, c ->
                    out.append("<th style=\"text-align:${aligns.getOrElse(ci) { "left" }}\">${renderInline(c, footnotes)}</th>")
                }
                out.append("</tr></thead><tbody>")
                while (i < lines.size && lines[i].text.contains('|') && lines[i].text.trim().isNotEmpty()) {
                    val cells = splitTableRow(lines[i++].text)
                    out.append("<tr>")
                    head.indices.forEach { ci ->
                        out.append("<td style=\"text-align:${aligns.getOrElse(ci) { "left" }}\">${renderInline(cells.getOrElse(ci) { "" }, footnotes)}</td>")
                    }
                    out.append("</tr>")
                }
                out.append("</tbody></table></div>\n")
                continue
            }
            if (RE_LIST_ITEM.matches(l)) {
                val firstMatch = RE_LIST_ITEM.matchEntire(l)!!
                val ordered = firstMatch.groupValues[2].endsWith(".")
                val tag = if (ordered) "ol" else "ul"
                out.append("<$tag>")
                while (i < lines.size) {
                    val itemLine = lines[i]
                    val lm = RE_LIST_ITEM.matchEntire(itemLine.text) ?: break
                    val indentPx = (lm.groupValues[1].replace("\t", "  ").length / 2) * 18
                    val body = lm.groupValues[3]
                    i++
                    val task = RE_TASK_ITEM.matchEntire(body)
                    if (task != null) {
                        val checked = task.groupValues[1] != " "
                        val styleAttr = if (indentPx > 0) " style=\"padding-left:${indentPx}px\"" else ""
                        val input = if (interactive && depth == 0) {
                            taskInput(itemLine.origIdx, checked)
                        } else {
                            "<input type=\"checkbox\" class=\"md-task\"${if (checked) " checked" else ""} disabled>"
                        }
                        out.append("<li class=\"task-item\"$styleAttr>$input<span>${renderInline(task.groupValues[2], footnotes)}</span></li>")
                    } else {
                        val styleAttr = if (indentPx > 0) " style=\"margin-left:${indentPx}px\"" else ""
                        out.append("<li$styleAttr>${renderInline(body, footnotes)}</li>")
                    }
                }
                out.append("</$tag>\n")
                continue
            }

            val pBuf = mutableListOf<String>()
            while (i < lines.size && lines[i].text.trim().isNotEmpty() && !RE_BLOCK_START.containsMatchIn(lines[i].text)) {
                if (lines[i].text.contains('|') && i + 1 < lines.size && RE_TABLE_SEP.matches(lines[i + 1].text)) break
                pBuf.add(lines[i++].text)
            }
            if (pBuf.isNotEmpty()) {
                out.append("<p>${renderInline(pBuf.joinToString(" "), footnotes)}</p>\n")
            }
            if (i == iterStart) {
                out.append("<p>${renderInline(lines[i].text, footnotes)}</p>\n")
                i++
            }
        }

        if (footnotes.isNotEmpty()) {
            out.append("<section class=\"md-fn-sec\"><ol>")
            footnotes.forEach { (id, txt) ->
                out.append("<li id=\"fn-$id\">${renderInline(txt, footnotes)}</li>")
            }
            out.append("</ol></section>\n")
        }
        var html = out.toString()
        if (hasToc) {
            val toc = buildString {
                append("<nav class=\"md-toc\"><div class=\"md-toc-title\">Table of Contents</div><ul>")
                headings.forEach { (lvl, txt) ->
                    val slug = txt.lowercase().replace(RE_SLUG, "-").trim('-')
                    append("<li style=\"margin-left:${(lvl - 1) * 14}px\"><a href=\"#$slug\">${escHtml(replaceEmojis(txt))}</a></li>")
                }
                append("</ul></nav>")
            }
            html = html.replace("<!--MD_TOC-->", toc)
        }
        return html
    }

    /** Clean Unicode math converter for DOCX & offline HTML fallback. */
    private fun latexToUnicode(tex: String): String {
        var s = tex.trim()
        val fracRe = Regex("""\\d?t?frac\{([^{}]+)\}\{([^{}]+)\}""")
        repeat(4) {
            s = fracRe.replace(s) { m -> "${m.groupValues[1]} / ${m.groupValues[2]}" }
        }
        val sqrtRe = Regex("""\\sqrt\{([^{}]+)\}""")
        repeat(3) {
            s = sqrtRe.replace(s) { m -> "\u221A(${m.groupValues[1]})" }
        }
        s = Regex("""\\text\{([^{}]*)\}""").replace(s, "$1")
        val syms = mapOf(
            "infty" to "\u221E", "int" to "\u222B", "sum" to "\u2211", "prod" to "\u220F",
            "pi" to "\u03C0", "alpha" to "\u03B1", "beta" to "\u03B2", "gamma" to "\u03B3",
            "delta" to "\u03B4", "Delta" to "\u0394", "theta" to "\u03B8", "lambda" to "\u03BB",
            "mu" to "\u03BC", "sigma" to "\u03C3", "omega" to "\u03C9", "Omega" to "\u03A9",
            "pm" to "\u00B1", "times" to "\u00D7", "cdot" to "\u00B7", "div" to "\u00F7",
            "leq" to "\u2264", "le" to "\u2264", "geq" to "\u2265", "ge" to "\u2265",
            "neq" to "\u2260", "ne" to "\u2260", "approx" to "\u2248", "rightarrow" to "\u2192",
            "leftarrow" to "\u2190", "Rightarrow" to "\u21D2", "partial" to "\u2202",
            "," to " ", ";" to " ", "quad" to "  ", "left" to "", "right" to ""
        )
        // Whole command names only: \left must not be read as \le followed by "ft"
        s = RE_LATEX_COMMAND.replace(s) { syms[it.groupValues[1]] ?: it.value }
        s = s.replace("{", "").replace("}", "")
        val supMap = mapOf('0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹', '-' to '⁻', '+' to '⁺')
        val subMap = mapOf('0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄', '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉')
        s = Regex("""\^([0-9+-])""").replace(s) { supMap[it.groupValues[1][0]]?.toString() ?: it.value }
        s = Regex("""_([0-9])""").replace(s) { subMap[it.groupValues[1][0]]?.toString() ?: it.value }
        return s.replace(Regex("""\s{2,}"""), " ").trim()
    }

    /**
     * Full-featured OOXML (.docx) generator — zero extra Gradle dependencies.
     * Resolves frontmatter, [TOC], bold/italic/strike/highlight/code/kbd/sup/sub/links/footnotes,
     * GitHub callouts, checklists, nested lists, real Word <w:tbl> tables, Unicode LaTeX math,
     * code blocks, and <details> sections.
     */
    fun buildDocxBytes(title: String, source: String): ByteArray {
        val rawLines = source.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val bodyXml = StringBuilder(source.length * 3)
        val linkTargets = mutableListOf<String>()

        var startIdx = 0
        val fmMeta = mutableListOf<Pair<String, String>>()
        if (rawLines.size >= 3 && rawLines[0].trim() == "---") {
            val endIdx = rawLines.drop(1).indexOfFirst { it.trim() == "---" || it.trim() == "..." }
            if (endIdx > 0) {
                for (k in 1..endIdx) {
                    val m = RE_FM_ROW.matchEntire(rawLines[k])
                    if (m != null) fmMeta.add(m.groupValues[1] to m.groupValues[2])
                }
                startIdx = endIdx + 2
            }
        }

        val footnotes = LinkedHashMap<String, String>()
        val lines = mutableListOf<String>()
        val headings = mutableListOf<Pair<Int, String>>()
        for (k in startIdx until rawLines.size) {
            val l = rawLines[k]
            val fn = RE_FN_DEF.matchEntire(l)
            if (fn != null) {
                footnotes[fn.groupValues[1]] = fn.groupValues[2]
            } else {
                lines.add(l)
                val hm = RE_HEADING.matchEntire(l.trim())
                if (hm != null) headings.add(hm.groupValues[1].length to hm.groupValues[2])
            }
        }

        fun runXml(
            text: String,
            bold: Boolean = false,
            italic: Boolean = false,
            strike: Boolean = false,
            underline: Boolean = false,
            sizeHalfPt: Int = 22,
            colorHex: String? = null,
            fillHex: String? = null,
            fontName: String? = null,
            vertAlign: String? = null
        ): String = buildString {
            // Word requires these elements in exactly this order
            append("<w:r><w:rPr>")
            if (fontName != null) append("<w:rFonts w:ascii=\"$fontName\" w:hAnsi=\"$fontName\"/>")
            if (bold) append("<w:b/>")
            if (italic) append("<w:i/>")
            if (strike) append("<w:strike/>")
            if (colorHex != null) append("<w:color w:val=\"$colorHex\"/>")
            append("<w:sz w:val=\"$sizeHalfPt\"/>")
            if (underline) append("<w:u w:val=\"single\"/>")
            if (fillHex != null) append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$fillHex\"/>")
            if (vertAlign != null) append("<w:vertAlign w:val=\"$vertAlign\"/>")
            append("</w:rPr><w:t xml:space=\"preserve\">${escXml(text)}</w:t></w:r>")
        }

        val inlineTokenRe = Regex(
            """(`[^`]+`|<kbd>[^<]+</kbd>|\$\$[^$\n]+?\$\$|$INLINE_MATH|==[^=\n]+==|~~[^~]+~~|\*\*\*[^*]+\*\*\*|\*\*[^*]+\*\*|(?<!\w)\*[^*\s][^*]*\*|\^[^^\s]+\^|(?<!~)~[^~\s]+~(?!~)|\[[^\]]+]\([^)]+\)|\[\^[^\]]+])""",
            RegexOption.IGNORE_CASE
        )

        fun buildInlineRuns(
            raw: String,
            baseSize: Int = 22,
            baseBold: Boolean = false,
            baseColor: String? = null
        ): String {
            val text = replaceEmojis(raw)
            val sb = StringBuilder()
            var last = 0
            for (m in inlineTokenRe.findAll(text)) {
                if (m.range.first > last) {
                    sb.append(runXml(text.substring(last, m.range.first), bold = baseBold, sizeHalfPt = baseSize, colorHex = baseColor))
                }
                val tok = m.value
                when {
                    tok.startsWith("`") && tok.endsWith("`") -> {
                        sb.append(runXml(tok.substring(1, tok.length - 1), bold = baseBold, sizeHalfPt = (baseSize - 2).coerceAtLeast(18), colorHex = "334155", fillHex = "EEF2F6", fontName = "Courier New"))
                    }
                    tok.startsWith("<kbd>", ignoreCase = true) -> {
                        val inner = tok.substring(5, tok.length - 6)
                        sb.append(runXml(" $inner ", bold = true, sizeHalfPt = (baseSize - 3).coerceAtLeast(17), colorHex = "1E293B", fillHex = "E2E8F0", fontName = "Courier New"))
                    }
                    tok.startsWith("$$") && tok.endsWith("$$") -> {
                        sb.append(runXml(latexToUnicode(tok.substring(2, tok.length - 2)), italic = true, sizeHalfPt = baseSize, colorHex = baseColor, fontName = "Cambria Math"))
                    }
                    tok.startsWith("$") && tok.endsWith("$") -> {
                        sb.append(runXml(latexToUnicode(tok.substring(1, tok.length - 1)), italic = true, sizeHalfPt = baseSize, colorHex = baseColor, fontName = "Cambria Math"))
                    }
                    tok.startsWith("==") && tok.endsWith("==") -> {
                        sb.append(runXml(tok.substring(2, tok.length - 2), bold = baseBold, sizeHalfPt = baseSize, colorHex = baseColor, fillHex = "FEF08A"))
                    }
                    tok.startsWith("~~") && tok.endsWith("~~") -> {
                        sb.append(runXml(tok.substring(2, tok.length - 2), bold = baseBold, strike = true, sizeHalfPt = baseSize, colorHex = "64748B"))
                    }
                    tok.startsWith("***") && tok.endsWith("***") -> {
                        sb.append(runXml(tok.substring(3, tok.length - 3), bold = true, italic = true, sizeHalfPt = baseSize, colorHex = baseColor))
                    }
                    tok.startsWith("**") && tok.endsWith("**") -> {
                        sb.append(runXml(tok.substring(2, tok.length - 2), bold = true, sizeHalfPt = baseSize, colorHex = baseColor))
                    }
                    tok.startsWith("*") && tok.endsWith("*") -> {
                        sb.append(runXml(tok.substring(1, tok.length - 1), bold = baseBold, italic = true, sizeHalfPt = baseSize, colorHex = baseColor))
                    }
                    tok.startsWith("^") && tok.endsWith("^") -> {
                        sb.append(runXml(tok.substring(1, tok.length - 1), bold = baseBold, sizeHalfPt = baseSize, colorHex = baseColor, vertAlign = "superscript"))
                    }
                    tok.startsWith("~") && tok.endsWith("~") -> {
                        sb.append(runXml(tok.substring(1, tok.length - 1), bold = baseBold, sizeHalfPt = baseSize, colorHex = baseColor, vertAlign = "subscript"))
                    }
                    tok.startsWith("[^") && tok.endsWith("]") -> {
                        val id = tok.substring(2, tok.length - 1)
                        sb.append(runXml("[$id]", bold = true, sizeHalfPt = baseSize, colorHex = "0E7490", vertAlign = "superscript"))
                    }
                    tok.startsWith("[") && tok.contains("](") -> {
                        val label = tok.substring(1, tok.indexOf("]("))
                        val target = tok.substring(tok.indexOf("](") + 2, tok.length - 1).trim()
                        val run = runXml(label, bold = baseBold, underline = true, sizeHalfPt = baseSize, colorHex = "0E7490")
                        when {
                            RE_WEB_LINK.matches(target) -> {
                                linkTargets.add(target)
                                sb.append("<w:hyperlink r:id=\"rIdLink${linkTargets.size}\">$run</w:hyperlink>")
                            }
                            target.startsWith("#") -> sb.append(run)
                            else -> sb.append(run).append(runXml(" ($target)", bold = baseBold, sizeHalfPt = baseSize, colorHex = baseColor))
                        }
                    }
                    else -> sb.append(runXml(tok, bold = baseBold, sizeHalfPt = baseSize, colorHex = baseColor))
                }
                last = m.range.last + 1
            }
            if (last < text.length) {
                sb.append(runXml(text.substring(last), bold = baseBold, sizeHalfPt = baseSize, colorHex = baseColor))
            }
            return sb.toString()
        }

        fun addStyledParagraph(
            runsXml: String,
            spaceBefore: Int = 60,
            spaceAfter: Int = 80,
            indentLeft: Int = 0,
            align: String? = null,
            fillHex: String? = null,
            leftBorderHex: String? = null,
            bottomBorderHex: String? = null
        ) {
            bodyXml.append("<w:p><w:pPr>")
            if (leftBorderHex != null || bottomBorderHex != null) {
                bodyXml.append("<w:pBdr>")
                if (leftBorderHex != null) bodyXml.append("<w:left w:val=\"single\" w:sz=\"18\" w:space=\"8\" w:color=\"$leftBorderHex\"/>")
                if (bottomBorderHex != null) bodyXml.append("<w:bottom w:val=\"single\" w:sz=\"6\" w:space=\"4\" w:color=\"$bottomBorderHex\"/>")
                bodyXml.append("</w:pBdr>")
            }
            if (fillHex != null) bodyXml.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$fillHex\"/>")
            bodyXml.append("<w:spacing w:before=\"$spaceBefore\" w:after=\"$spaceAfter\"/>")
            if (indentLeft > 0) bodyXml.append("<w:ind w:left=\"$indentLeft\"/>")
            if (align != null) bodyXml.append("<w:jc w:val=\"$align\"/>")
            bodyXml.append("</w:pPr>$runsXml</w:p>")
        }

        if (fmMeta.isNotEmpty()) {
            fmMeta.forEach { (k, v) ->
                val runs = runXml("${k.replaceFirstChar { it.uppercase() }}: ", bold = true, sizeHalfPt = 19, colorHex = "0E7490") +
                    runXml(v, sizeHalfPt = 19, colorHex = "475569")
                addStyledParagraph(runs, spaceBefore = 20, spaceAfter = 20, indentLeft = 180, fillHex = "F8FAFC", leftBorderHex = "0E7490")
            }
            bodyXml.append("<w:p/>")
        }

        var i = 0
        while (i < lines.size) {
            val iterStart = i
            val l = lines[i]
            val trimmed = l.trim()
            if (trimmed.isEmpty()) {
                i++
                continue
            }
            if (trimmed.equals("[TOC]", ignoreCase = true)) {
                if (headings.isNotEmpty()) {
                    addStyledParagraph(runXml("TABLE OF CONTENTS", bold = true, sizeHalfPt = 18, colorHex = "64748B"), spaceBefore = 100, spaceAfter = 40, indentLeft = 160, fillHex = "F8FAFC", leftBorderHex = "CBD5E1")
                    headings.forEach { (lvl, hTxt) ->
                        addStyledParagraph(
                            runXml("• ${replaceEmojis(hTxt)}", sizeHalfPt = 20, colorHex = "0E7490"),
                            spaceBefore = 15, spaceAfter = 15, indentLeft = 220 + (lvl - 1) * 240, fillHex = "F8FAFC", leftBorderHex = "CBD5E1"
                        )
                    }
                }
                i++
                continue
            }
            if (trimmed.startsWith("$$")) {
                val tex = if (trimmed.length > 4 && trimmed.endsWith("$$")) {
                    i++; trimmed.substring(2, trimmed.length - 2).trim()
                } else {
                    i++
                    val buf = mutableListOf<String>()
                    while (i < lines.size && !lines[i].trim().endsWith("$$")) buf.add(lines[i++])
                    if (i < lines.size) {
                        val endL = lines[i++].trim()
                        if (endL.length > 2) buf.add(endL.removeSuffix("$$"))
                    }
                    buf.joinToString(" ").trim()
                }
                addStyledParagraph(
                    runXml(latexToUnicode(tex), italic = true, sizeHalfPt = 25, colorHex = "0F172A", fontName = "Cambria Math"),
                    spaceBefore = 120, spaceAfter = 120, align = "center", fillHex = "F8FAFC"
                )
                continue
            }
            val fence = RE_FENCE_OPEN.matchEntire(l)
            if (fence != null) {
                val lang = fence.groupValues[2].trim().uppercase().substringBefore(' ')
                i++
                val buf = mutableListOf<String>()
                while (i < lines.size && !RE_FENCE_CLOSE.matches(lines[i])) buf.add(lines[i++])
                if (i < lines.size) i++
                if (lang.isNotEmpty()) {
                    addStyledParagraph(runXml(lang, bold = true, sizeHalfPt = 16, colorHex = "475569", fontName = "Courier New"), spaceBefore = 100, spaceAfter = 0, indentLeft = 180, fillHex = "E2E8F0", leftBorderHex = "64748B")
                }
                buf.forEachIndexed { idx, codeLine ->
                    addStyledParagraph(
                        runXml(codeLine.ifEmpty { " " }, sizeHalfPt = 18, colorHex = "1E293B", fontName = "Courier New"),
                        spaceBefore = if (lang.isEmpty() && idx == 0) 80 else 0,
                        spaceAfter = if (idx == buf.lastIndex) 100 else 0,
                        indentLeft = 180, fillHex = "F4F6FA", leftBorderHex = "94A3B8"
                    )
                }
                continue
            }
            if (trimmed.startsWith("<details", ignoreCase = true)) {
                i++
                var summary = "Details"
                val inner = mutableListOf<String>()
                while (i < lines.size && !lines[i].trim().equals("</details>", ignoreCase = true)) {
                    val sm = RE_SUMMARY.matchEntire(lines[i])
                    if (sm != null) summary = sm.groupValues[1] else if (lines[i].trim().isNotEmpty()) inner.add(lines[i])
                    i++
                }
                if (i < lines.size) i++
                addStyledParagraph(runXml("▸ $summary", bold = true, sizeHalfPt = 21, colorHex = "0E7490"), spaceBefore = 100, spaceAfter = 30, indentLeft = 180, fillHex = "F8FAFC", leftBorderHex = "0E7490")
                inner.forEach { innerLine ->
                    addStyledParagraph(buildInlineRuns(innerLine, baseSize = 21), spaceBefore = 20, spaceAfter = 40, indentLeft = 240, fillHex = "F8FAFC", leftBorderHex = "0E7490")
                }
                continue
            }
            val hm = RE_HEADING.matchEntire(trimmed)
            if (hm != null) {
                val lvl = hm.groupValues[1].length
                val sz = when (lvl) { 1 -> 34; 2 -> 28; 3 -> 24; else -> 22 }
                val color = when (lvl) { 1 -> "0E7490"; 2 -> "0C4E54"; else -> "1E3A5F" }
                addStyledParagraph(
                    buildInlineRuns(hm.groupValues[2], baseSize = sz, baseBold = true, baseColor = color),
                    spaceBefore = if (lvl == 1) 240 else 180,
                    spaceAfter = 90,
                    bottomBorderHex = if (lvl <= 2) "CBD5E1" else null
                )
                i++
                continue
            }
            if (RE_HR.matches(trimmed)) {
                addStyledParagraph(runXml(""), spaceBefore = 80, spaceAfter = 80, bottomBorderHex = "CBD5E1")
                i++
                continue
            }
            if (trimmed.startsWith(">")) {
                val bq = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    bq.add(lines[i++].trim().removePrefix(">").trimStart())
                }
                val cm = bq.firstOrNull()?.let { RE_CALLOUT.matchEntire(it) }
                if (cm != null) {
                    val kind = cm.groupValues[1].uppercase()
                    val (bg, bar, tc) = when (kind) {
                        "TIP" -> Triple("ECFDF5", "15803D", "15803D")
                        "IMPORTANT" -> Triple("F5F3FF", "7C3AED", "7C3AED")
                        "WARNING" -> Triple("FFFBEB", "D97706", "B45309")
                        "CAUTION" -> Triple("FEF2F2", "DC2626", "DC2626")
                        else -> Triple("EFF6FF", "2563EB", "1D4ED8")
                    }
                    addStyledParagraph(runXml(kind, bold = true, sizeHalfPt = 20, colorHex = tc), spaceBefore = 100, spaceAfter = 20, indentLeft = 220, fillHex = bg, leftBorderHex = bar)
                    bq.drop(1).filter { it.isNotBlank() }.forEach { bLine ->
                        addStyledParagraph(buildInlineRuns(bLine, baseSize = 21), spaceBefore = 20, spaceAfter = 50, indentLeft = 220, fillHex = bg, leftBorderHex = bar)
                    }
                } else {
                    bq.filter { it.isNotBlank() }.forEach { bLine ->
                        addStyledParagraph(buildInlineRuns(bLine, baseSize = 21, baseColor = "475569"), spaceBefore = 30, spaceAfter = 30, indentLeft = 240, leftBorderHex = "94A3B8")
                    }
                }
                continue
            }
            if (l.contains('|') && i + 1 < lines.size && RE_TABLE_SEP.matches(lines[i + 1])) {
                val headers = splitTableRow(l)
                val aligns = splitTableRow(lines[i + 1]).map { c ->
                    when {
                        c.startsWith(":") && c.endsWith(":") -> "center"
                        c.endsWith(":") -> "right"
                        else -> "left"
                    }
                }
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].contains('|') && lines[i].trim().isNotEmpty()) {
                    rows.add(splitTableRow(lines[i++]))
                }
                if (headers.isNotEmpty()) {
                    val colW = (9000 / headers.size).coerceAtLeast(1000)
                    bodyXml.append("<w:tbl><w:tblPr><w:tblW w:w=\"9000\" w:type=\"dxa\"/><w:tblBorders>")
                    listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach { side ->
                        bodyXml.append("<w:$side w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
                    }
                    bodyXml.append("</w:tblBorders><w:tblCellMar><w:top w:w=\"80\" w:type=\"dxa\"/><w:left w:w=\"110\" w:type=\"dxa\"/><w:bottom w:w=\"80\" w:type=\"dxa\"/><w:right w:w=\"110\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>")
                    bodyXml.append("<w:tblGrid>" + "<w:gridCol w:w=\"$colW\"/>".repeat(headers.size) + "</w:tblGrid>")
                    bodyXml.append("<w:tr><w:trPr><w:cantSplit/><w:tblHeader/></w:trPr>")
                    headers.forEachIndexed { ci, h ->
                        val jc = aligns.getOrElse(ci) { "left" }
                        bodyXml.append("<w:tc><w:tcPr><w:tcW w:w=\"$colW\" w:type=\"dxa\"/><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"E0F2F7\"/></w:tcPr>")
                        bodyXml.append("<w:p><w:pPr><w:spacing w:before=\"20\" w:after=\"20\"/><w:jc w:val=\"$jc\"/></w:pPr>${buildInlineRuns(h, baseSize = 20, baseBold = true, baseColor = "0B5D74")}</w:p></w:tc>")
                    }
                    bodyXml.append("</w:tr>")
                    rows.forEachIndexed { ri, rCells ->
                        val rowFill = if (ri % 2 == 1) "F8FAFC" else null
                        bodyXml.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
                        headers.indices.forEach { ci ->
                            val jc = aligns.getOrElse(ci) { "left" }
                            bodyXml.append("<w:tc><w:tcPr><w:tcW w:w=\"$colW\" w:type=\"dxa\"/>")
                            if (rowFill != null) bodyXml.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$rowFill\"/>")
                            bodyXml.append("</w:tcPr><w:p><w:pPr><w:spacing w:before=\"20\" w:after=\"20\"/><w:jc w:val=\"$jc\"/></w:pPr>${buildInlineRuns(rCells.getOrElse(ci) { "" }, baseSize = 20)}</w:p></w:tc>")
                        }
                        bodyXml.append("</w:tr>")
                    }
                    bodyXml.append("</w:tbl><w:p/>")
                }
                continue
            }
            val lm = RE_LIST_ITEM.matchEntire(l)
            if (lm != null) {
                val indentLvl = lm.groupValues[1].replace("\t", "  ").length / 2
                val marker = lm.groupValues[2]
                val body = lm.groupValues[3]
                val task = RE_TASK_ITEM.matchEntire(body)
                val runs = if (task != null) {
                    val checked = task.groupValues[1] != " "
                    val box = if (checked) "\u2611 " else "\u2610 "
                    runXml(box, bold = true, sizeHalfPt = 22, colorHex = if (checked) "15803D" else "64748B") +
                        buildInlineRuns(task.groupValues[2], baseSize = 22)
                } else {
                    val bullet = if (marker.endsWith(".")) "$marker " else "• "
                    runXml(bullet, bold = true, sizeHalfPt = 22, colorHex = "0E7490") +
                        buildInlineRuns(body, baseSize = 22)
                }
                addStyledParagraph(runs, spaceBefore = 30, spaceAfter = 30, indentLeft = 360 + indentLvl * 360)
                i++
                continue
            }

            addStyledParagraph(buildInlineRuns(l, baseSize = 22), spaceBefore = 40, spaceAfter = 70)
            i++
            if (i == iterStart) i++
        }

        if (footnotes.isNotEmpty()) {
            addStyledParagraph(runXml(""), spaceBefore = 120, spaceAfter = 40, bottomBorderHex = "CBD5E1")
            footnotes.forEach { (id, txt) ->
                val runs = runXml("[$id] ", bold = true, sizeHalfPt = 19, colorHex = "0E7490") +
                    buildInlineRuns(txt, baseSize = 19, baseColor = "64748B")
                addStyledParagraph(runs, spaceBefore = 20, spaceAfter = 20)
            }
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <w:body>$bodyXml<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr></w:body>
</w:document>"""

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val documentRels = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            linkTargets.forEachIndexed { idx, target ->
                append("""<Relationship Id="rIdLink${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink" Target="${escXml(target)}" TargetMode="External"/>""")
            }
            append("</Relationships>")
        }

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun put(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put("[Content_Types].xml", contentTypes)
            put("_rels/.rels", rels)
            put("word/document.xml", documentXml)
            put("word/_rels/document.xml.rels", documentRels)
        }
        return baos.toByteArray()
    }
}
