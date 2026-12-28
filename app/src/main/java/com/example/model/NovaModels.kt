package com.example.model

import kotlinx.serialization.Serializable
import java.util.UUID

enum class NovaLanguage(
    val id: String,
    val displayName: String,
    val extension: String,
    val commentPrefix: String
) {
    TEXT("text", "Plain text", ".txt", "#"),
    MARKDOWN("markdown", "Markdown", ".md", ">"),
    MERMAID("mermaid", "Mermaid", ".mmd", "%%"),
    JAVASCRIPT("javascript", "JavaScript", ".js", "//"),
    PYTHON("python", "Python", ".py", "#"),
    C("c", "C", ".c", "//"),
    CPP("cpp", "C++", ".cpp", "//"),
    JAVA("java", "Java", ".java", "//"),
    RUST("rust", "Rust", ".rs", "//"),
    HTML("html", "HTML", ".html", "<!--"),
    CSS("css", "CSS", ".css", "/*"),
    JSON("json", "JSON", ".json", "//"),
    SQL("sql", "SQL", ".sql", "--"),
    SHELL("shell", "Shell", ".sh", "#"),
    BATCH("batch", "Batch", ".bat", "REM"),
    XML("xml", "XML", ".xml", "<!--");

    companion object {
        fun fromId(id: String): NovaLanguage =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: TEXT

        fun fromFileName(name: String): NovaLanguage {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "js", "mjs", "ts", "jsx", "tsx" -> JAVASCRIPT
                "md", "markdown" -> MARKDOWN
                "mmd", "mermaid" -> MERMAID
                "html", "htm" -> HTML
                "css" -> CSS
                "py" -> PYTHON
                "rs" -> RUST
                "json" -> JSON
                "sql" -> SQL
                "sh", "bash", "zsh" -> SHELL
                "c", "h" -> C
                "cpp", "cc", "cxx", "hpp" -> CPP
                "java", "kt", "kts", "cs" -> JAVA
                "bat", "cmd" -> BATCH
                "xml", "svg" -> XML
                else -> TEXT
            }
        }
    }
}

enum class NovaTheme(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED Black"),
    SEPIA("Sepia"),
    NORD("Nord")
}

enum class NovaFont(val label: String) {
    MONO("Monospace"),
    SANS("Sans serif"),
    SERIF("Serif")
}

@Serializable
data class NovaTab(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Welcome",
    val content: String = "",
    val savedContent: String = "",
    val langId: String = NovaLanguage.TEXT.id,
    val position: Int = 0,
    val updatedAt: String = "",
    val isMinimized: Boolean = false,
    val isDraft: Boolean = false
) {
    val language: NovaLanguage get() = NovaLanguage.fromId(langId)
    val isUnsaved: Boolean get() = content != savedContent || isDraft
}

data class NovaSettings(
    val theme: NovaTheme = NovaTheme.SYSTEM,
    val font: NovaFont = NovaFont.MONO,
    val fontSizeSp: Int = 14,
    val lineHeightMultiplier: Float = 1.65f,
    val tabSize: Int = 2,
    val wordWrap: Boolean = true,
    val showLineNumbers: Boolean = true,
    val highlightCurrentLine: Boolean = true,
    val showQuickBar: Boolean = true,
    val autoSaveDelayMs: Long = 1000L
)

data class NovaDocumentStats(
    val words: Int,
    val characters: Int,
    val charsNoSpaces: Int,
    val lines: Int,
    val paragraphs: Int,
    val sentences: Int,
    val uniqueWords: Int,
    val avgWordLength: String,
    val readingMinutes: Int
)

object NovaDefaults {
    val WELCOME_CONTENT = """
        # Welcome to NovaPad

        A fast, **feature-rich notepad** built right into Task Tracker — auto-saved locally and synced with your connected Google Sheet (`Notes` tab) and `NovaPad Notes` folder on Drive.

        ## Highlights

        - **Tabs** — create, rename, reorder, and switch between notes
        - **Command palette** — quick access to text transforms, line ops, and formatting
        - **Syntax highlighting** for Markdown, JavaScript, Python, C, C++, Java, Rust, HTML, CSS, JSON, SQL & more
        - **Live Markdown preview** — switch or split view to inspect rendered Markdown
        - **Find & replace** with match case, whole word, and regex modes
        - **Text tools** — sort & dedupe lines, change case, format JSON, Base64, URL encode
        - **Zen mode**, 4 themes (Light, Dark, Sepia, Nord), adjustable typography

        ## Try it

        1. Open **Tools** to transform text, format JSON, or sort lines
        2. Toggle **Markdown Preview** to see this note rendered
        3. Use **Find & Replace** to search with regex or case matching

        > Tip: your work is saved automatically as you type.
    """.trimIndent()
}
