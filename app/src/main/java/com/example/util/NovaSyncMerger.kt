package com.example.util

import com.example.model.NovaDefaults
import com.example.model.NovaLanguage
import com.example.model.NovaTab
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.UUID

@Serializable
data class NovaSyncMeta(
    val sheetId: String = "",
    val baseTabs: List<NovaTab> = emptyList(),
    val baseUpdatedAt: String? = null,
    val localDirty: Boolean = false,
    val localUpdatedAtMs: Long = 0L
)

data class ThreeWayTextMergeResult(
    val text: String,
    val hadConflict: Boolean
)

data class NovaTabConflict(
    val tabId: String,
    val tabName: String,
    val langId: String,
    val localContent: String,
    val remoteContent: String,
    val mergedContent: String
)

data class NovaTabsMergeResult(
    val mergedTabs: List<NovaTab>,
    val changedLocally: Boolean,
    val shouldPush: Boolean,
    val conflictCount: Int,
    val remoteUpdatedCount: Int,
    val remoteAddedCount: Int,
    val localDeletedCount: Int,
    val remoteDeletedCount: Int,
    val conflicts: List<NovaTabConflict> = emptyList()
)

/**
 * Conflict-free 3-way merge engine for NovaPad tabs and note text.
 * Matches the web application's 3-way merge protocol so mobile and web edits
 * synchronize cleanly through the Google Sheet "Notes" tab without overwriting each other.
 */
object NovaSyncMerger {
    private const val MAX_LCS_CELLS = 450_000
    const val NOTE_CELL_LIMIT = 45_000
    private val CHUNK_SUFFIX_RE = Regex("^(.*?)__part(\\d+)of(\\d+)$")
    private val CONFLICT_BLOCK_RE = Regex(
        "(?m)^<<<<<<<[^\n]*\n([\\s\\S]*?)^=======\n([\\s\\S]*?)^>>>>>>>[^\n]*(?:\n|$)"
    )
    private val WEB_WELCOME_PREFIX = "# Welcome to NovaPad"

    private data class DiffHunk(
        val baseStart: Int,
        val baseEnd: Int,
        val lines: List<String>
    )

    fun normalizeTabKey(name: String): String = name.trim().lowercase()

    fun normalizeText(raw: String): String =
        raw.replace("\r\n", "\n").replace("\r", "\n")

    fun normalizeTabs(tabs: List<NovaTab>): List<NovaTab> {
        val seen = HashSet<String>()
        val result = ArrayList<NovaTab>(tabs.size)
        for ((index, tab) in tabs.withIndex()) {
            var name = tab.name.trim().ifEmpty { "Untitled" }
            var key = normalizeTabKey(name)
            if (key in seen) {
                var suffix = 2
                while (normalizeTabKey("$name ($suffix)") in seen) {
                    suffix += 1
                }
                name = "$name ($suffix)"
                key = normalizeTabKey(name)
            }
            seen.add(key)
            val content = normalizeText(tab.content)
            val langId = tab.langId.trim().ifEmpty { NovaLanguage.TEXT.id }
            result.add(
                tab.copy(
                    id = tab.id.ifBlank { UUID.randomUUID().toString() },
                    name = name,
                    langId = langId,
                    content = content,
                    savedContent = content,
                    position = index
                )
            )
        }
        return result
    }

    fun tabsFingerprint(tabs: List<NovaTab>): String {
        val normalized = normalizeTabs(tabs)
        return buildString {
            normalized.forEach { t ->
                append(t.name.length).append(':').append(t.name).append('|')
                append(t.langId.length).append(':').append(t.langId).append('|')
                append(t.content.length).append(':').append(t.content).append('\u001E')
            }
        }
    }

    fun isDefaultSeedTabs(tabs: List<NovaTab>): Boolean {
        if (tabs.isEmpty()) return true
        if (tabs.size == 1) {
            val only = tabs[0]
            val key = normalizeTabKey(only.name)
            val trimmed = normalizeText(only.content).trim()
            if (trimmed.isEmpty()) return true
            if (key == "welcome") {
                val androidDefault = normalizeText(NovaDefaults.WELCOME_CONTENT).trim()
                if (trimmed == androidDefault) return true
                // Also recognize unmodified Web default Welcome seed
                if (trimmed.startsWith(WEB_WELCOME_PREFIX) &&
                    trimmed.contains("Made with") &&
                    trimmed.contains("quick notes, code snippets, and everything in between.")
                ) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Encodes NovaPad tabs into Google Sheets rows (`A:E`: Tab name, Language, Content, Updated, Tab ID).
     * Notes exceeding 45,000 characters are natively chunked across continuation rows (`<name>__part1ofN`)
     * matching the Web app's exact chunking protocol so zero text is ever truncated.
     */
    fun encodeNovaTabsToSheetRows(
        tabs: List<NovaTab>,
        nowIso: String = Instant.now().toString(),
        cellLimit: Int = NOTE_CELL_LIMIT
    ): Pair<List<List<String>>, Boolean> {
        var chunked = false
        val rows = mutableListOf(listOf("Tab name", "Language", "Content", "Updated", "Tab ID"))
        for (t in tabs) {
            val name = t.name.trim().ifEmpty { "Untitled" }
            val lang = t.langId.trim().ifEmpty { NovaLanguage.TEXT.id }
            val content = normalizeText(t.content)
            val updated = t.updatedAt.ifBlank { nowIso }
            val tabId = t.id.ifBlank { UUID.randomUUID().toString() }
            if (content.length <= cellLimit) {
                rows.add(listOf(name, lang, content, updated, tabId))
                continue
            }
            chunked = true
            val parts = mutableListOf<String>()
            var i = 0
            while (i < content.length) {
                var end = (i + cellLimit).coerceAtMost(content.length)
                // Never cut an emoji (surrogate pair) in half: Sheets would store two broken characters
                if (end < content.length && end - i > 1 && content[end - 1].isHighSurrogate()) end -= 1
                parts.add(content.substring(i, end))
                i = end
            }
            val total = parts.size
            parts.forEachIndexed { idx, chunk ->
                rows.add(listOf("${name}__part${idx + 1}of$total", lang, chunk, updated, tabId))
            }
        }
        return rows to chunked
    }

    /**
     * Reassembles chunked continuation rows (`__partXofN`) back into full `NovaTab` entries
     * while remaining 100% compatible with legacy 4-column (`A:D`) rows.
     */
    fun decodeNovaSheetRows(rawRows: List<List<String>>): Pair<List<NovaTab>, String?> {
        var maxUpdatedAt: String? = null
        class ChunkGroup(
            val name: String,
            val lang: String,
            var updatedAt: String,
            val id: String,
            val parts: MutableMap<Int, String> = LinkedHashMap()
        )
        val entries = mutableListOf<Any>()
        val groups = LinkedHashMap<String, ChunkGroup>()

        for (row in rawRows) {
            val rawName = row.getOrElse(0) { "" }
            if (rawName.isBlank()) continue
            val lang = NovaLanguage.fromId(row.getOrElse(1) { NovaLanguage.TEXT.id }).id
            val content = normalizeText(row.getOrElse(2) { "" })
            val updatedAt = row.getOrElse(3) { "" }.trim()
            val tabId = row.getOrElse(4) { "" }.trim()
            if (updatedAt.isNotEmpty() && (maxUpdatedAt == null || updatedAt > maxUpdatedAt!!)) {
                maxUpdatedAt = updatedAt
            }
            val match = CHUNK_SUFFIX_RE.matchEntire(rawName)
            if (match != null) {
                val baseName = match.groupValues[1].trim().ifEmpty { "Untitled" }
                val partIdx = match.groupValues[2].toIntOrNull() ?: 0
                val total = match.groupValues[3].toIntOrNull() ?: 0
                if (partIdx in 1..total && total >= 2) {
                    val key = if (tabId.isNotEmpty()) "id:$tabId" else "name:${normalizeTabKey(baseName)}"
                    val group = groups[key] ?: ChunkGroup(
                        name = baseName,
                        lang = lang,
                        updatedAt = updatedAt,
                        id = tabId.ifBlank { UUID.randomUUID().toString() }
                    ).also {
                        groups[key] = it
                        entries.add(key)
                    }
                    if (updatedAt.isNotEmpty() && (group.updatedAt.isEmpty() || updatedAt > group.updatedAt)) {
                        group.updatedAt = updatedAt
                    }
                    group.parts[partIdx] = content
                    continue
                }
            }
            entries.add(
                NovaTab(
                    id = tabId.ifBlank { UUID.randomUUID().toString() },
                    name = rawName,
                    langId = lang,
                    content = content,
                    savedContent = content,
                    updatedAt = updatedAt
                )
            )
        }

        val tabs = entries.mapIndexed { idx, item ->
            when (item) {
                is NovaTab -> item.copy(position = idx)
                is String -> {
                    val g = groups[item]!!
                    val full = g.parts.entries.sortedBy { it.key }.joinToString("") { it.value }
                    NovaTab(
                        id = g.id,
                        name = g.name,
                        langId = g.lang,
                        content = full,
                        savedContent = full,
                        position = idx,
                        updatedAt = g.updatedAt
                    )
                }
                else -> throw IllegalStateException("Unexpected entry")
            }
        }
        return tabs to maxUpdatedAt
    }

    fun hasConflictMarkers(text: String): Boolean = CONFLICT_BLOCK_RE.containsMatchIn(text)

    /**
     * Resolves all `<<<<<<< Mobile / ======= / >>>>>>> Web` conflict blocks in [text].
     * [choice] must be "mobile", "web", or "both".
     */
    fun resolveConflictMarkers(text: String, choice: String): String {
        return CONFLICT_BLOCK_RE.replace(text) { m ->
            val mobilePart = m.groupValues[1]
            val webPart = m.groupValues[2]
            when (choice) {
                "mobile" -> mobilePart
                "web" -> webPart
                else -> mobilePart + webPart
            }
        }
    }

    fun tabsContentEqual(a: NovaTab, b: NovaTab): Boolean =
        a.name.trim() == b.name.trim() &&
            a.langId.ifBlank { NovaLanguage.TEXT.id } == b.langId.ifBlank { NovaLanguage.TEXT.id } &&
            normalizeText(a.content) == normalizeText(b.content)

    private fun splitLines(text: String): List<String> =
        if (text.isEmpty()) emptyList() else text.split("\n")

    private fun computeDiffHunks(base: List<String>, target: List<String>): List<DiffHunk> {
        var prefix = 0
        val minLen = minOf(base.size, target.size)
        while (prefix < minLen && base[prefix] == target[prefix]) {
            prefix += 1
        }
        var suffix = 0
        while (suffix < minLen - prefix && base[base.size - 1 - suffix] == target[target.size - 1 - suffix]) {
            suffix += 1
        }

        val midBase = base.subList(prefix, base.size - suffix)
        val midTarget = target.subList(prefix, target.size - suffix)
        if (midBase.isEmpty() && midTarget.isEmpty()) return emptyList()
        if (midBase.isEmpty() || midTarget.isEmpty() || midBase.size.toLong() * midTarget.size.toLong() > MAX_LCS_CELLS) {
            return listOf(DiffHunk(prefix, base.size - suffix, midTarget.toList()))
        }

        val m = midBase.size
        val n = midTarget.size
        val stride = n + 1
        val dp = IntArray((m + 1) * stride)
        for (i in m - 1 downTo 0) {
            val row = i * stride
            val nextRow = (i + 1) * stride
            for (j in n - 1 downTo 0) {
                dp[row + j] = if (midBase[i] == midTarget[j]) {
                    dp[nextRow + j + 1] + 1
                } else {
                    maxOf(dp[nextRow + j], dp[row + j + 1])
                }
            }
        }

        val hunks = mutableListOf<DiffHunk>()
        var i = 0
        var j = 0
        while (i < m || j < n) {
            if (i < m && j < n && midBase[i] == midTarget[j]) {
                i += 1
                j += 1
                continue
            }
            val startI = i
            val startJ = j
            while ((i < m || j < n) && !(i < m && j < n && midBase[i] == midTarget[j])) {
                if (i < m && (j == n || dp[(i + 1) * stride + j] >= dp[i * stride + j + 1])) {
                    i += 1
                } else {
                    j += 1
                }
            }
            hunks.add(
                DiffHunk(
                    baseStart = prefix + startI,
                    baseEnd = prefix + i,
                    lines = midTarget.subList(startJ, j).toList()
                )
            )
        }
        return hunks
    }

    /**
     * Line-based 3-way text merge between base, local (Mobile), and remote (Web/Sheet).
     */
    fun mergeTextThreeWay(
        base: String,
        local: String,
        remote: String,
        localLabel: String = "Mobile",
        remoteLabel: String = "Web"
    ): ThreeWayTextMergeResult {
        val b = normalizeText(base)
        val l = normalizeText(local)
        val r = normalizeText(remote)

        if (l == r) return ThreeWayTextMergeResult(l, false)
        if (l == b) return ThreeWayTextMergeResult(r, false)
        if (r == b || (l.startsWith(r) && r.startsWith(b))) return ThreeWayTextMergeResult(l, false)
        if (r.startsWith(l) && l.startsWith(b)) return ThreeWayTextMergeResult(r, false)

        val baseLines = splitLines(b)
        val localLines = splitLines(l)
        val remoteLines = splitLines(r)

        val localHunks = computeDiffHunks(baseLines, localLines)
        val remoteHunks = computeDiffHunks(baseLines, remoteLines)

        val out = mutableListOf<String>()
        var hadConflict = false
        var cursor = 0
        var li = 0
        var ri = 0

        while (li < localHunks.size || ri < remoteHunks.size) {
            val lh = localHunks.getOrNull(li)
            val rh = remoteHunks.getOrNull(ri)

            if (lh != null && (rh == null || lh.baseEnd < rh.baseStart || (lh.baseEnd == rh.baseStart && lh.baseStart < rh.baseStart))) {
                for (k in cursor until lh.baseStart) out.add(baseLines[k])
                out.addAll(lh.lines)
                cursor = lh.baseEnd
                li += 1
            } else if (rh != null && (lh == null || rh.baseEnd < lh.baseStart || (rh.baseEnd == lh.baseStart && rh.baseStart < lh.baseStart))) {
                for (k in cursor until rh.baseStart) out.add(baseLines[k])
                out.addAll(rh.lines)
                cursor = rh.baseEnd
                ri += 1
            } else if (lh != null && rh != null) {
                val regionStart = minOf(lh.baseStart, rh.baseStart)
                var regionEnd = maxOf(lh.baseEnd, rh.baseEnd)
                val groupLocal = mutableListOf(lh)
                val groupRemote = mutableListOf(rh)
                li += 1
                ri += 1

                var expanded = true
                while (expanded) {
                    expanded = false
                    while (li < localHunks.size && localHunks[li].baseStart <= regionEnd) {
                        regionEnd = maxOf(regionEnd, localHunks[li].baseEnd)
                        groupLocal.add(localHunks[li])
                        li += 1
                        expanded = true
                    }
                    while (ri < remoteHunks.size && remoteHunks[ri].baseStart <= regionEnd) {
                        regionEnd = maxOf(regionEnd, remoteHunks[ri].baseEnd)
                        groupRemote.add(remoteHunks[ri])
                        ri += 1
                        expanded = true
                    }
                }

                for (k in cursor until regionStart) out.add(baseLines[k])

                fun applyGroup(group: List<DiffHunk>): List<String> {
                    val res = mutableListOf<String>()
                    var pos = regionStart
                    for (h in group) {
                        for (k in pos until h.baseStart) res.add(baseLines[k])
                        res.addAll(h.lines)
                        pos = h.baseEnd
                    }
                    for (k in pos until regionEnd) res.add(baseLines[k])
                    return res
                }

                val localChunk = applyGroup(groupLocal)
                val remoteChunk = applyGroup(groupRemote)

                when {
                    localChunk == remoteChunk -> out.addAll(localChunk)
                    regionStart == regionEnd && regionStart == baseLines.size -> {
                        out.addAll(localChunk)
                        out.addAll(remoteChunk)
                    }
                    else -> {
                        hadConflict = true
                        out.add("<<<<<<< $localLabel")
                        out.addAll(localChunk)
                        out.add("=======")
                        out.addAll(remoteChunk)
                        out.add(">>>>>>> $remoteLabel")
                    }
                }
                cursor = regionEnd
            }
        }

        for (k in cursor until baseLines.size) out.add(baseLines[k])
        return ThreeWayTextMergeResult(out.joinToString("\n"), hadConflict)
    }

    private fun detectRenames(
        baseMap: Map<String, NovaTab>,
        otherMap: Map<String, NovaTab>
    ): Map<String, String> {
        val removed = baseMap.keys.filter { it !in otherMap }
        val added = otherMap.keys.filter { it !in baseMap }
        val renames = LinkedHashMap<String, String>()
        val claimed = HashSet<String>()
        for (oldKey in removed) {
            val oldContent = normalizeText(baseMap[oldKey]?.content.orEmpty()).trim()
            if (oldContent.isEmpty()) continue
            val match = added.firstOrNull { newKey ->
                newKey !in claimed && normalizeText(otherMap[newKey]?.content.orEmpty()).trim() == oldContent
            }
            if (match != null) {
                renames[oldKey] = match
                claimed.add(match)
            }
        }
        return renames
    }

    /**
     * Full 3-way merge of NovaPad tab collections (mirroring web's `Dr`).
     * Preserves local tab IDs where tabs match so active editor state stays stable.
     */
    fun mergeTabSets(
        base: List<NovaTab>?,
        local: List<NovaTab>,
        remote: List<NovaTab>,
        localDirty: Boolean
    ): NovaTabsMergeResult {
        val normLocal = normalizeTabs(local)
        val normRemote = normalizeTabs(remote)
        val normBase = base?.let { normalizeTabs(it) }

        val localFp = tabsFingerprint(normLocal)
        val remoteFp = tabsFingerprint(normRemote)

        val localIdByKey = normLocal.associate { normalizeTabKey(it.name) to it.id }
        fun withStableId(tab: NovaTab, fallbackId: String? = null): NovaTab {
            val id = fallbackId ?: localIdByKey[normalizeTabKey(tab.name)] ?: tab.id.ifBlank { UUID.randomUUID().toString() }
            return tab.copy(id = id)
        }

        // Fast path: identical content
        if (localFp == remoteFp && normLocal.isNotEmpty()) {
            val remoteMap = normRemote.associateBy { normalizeTabKey(it.name) }
            val updated = normLocal.map { t ->
                val r = remoteMap[normalizeTabKey(t.name)]
                if (!r?.updatedAt.isNullOrBlank()) t.copy(updatedAt = r!!.updatedAt) else t
            }
            return NovaTabsMergeResult(
                mergedTabs = updated,
                changedLocally = false,
                shouldPush = false,
                conflictCount = 0,
                remoteUpdatedCount = 0,
                remoteAddedCount = 0,
                localDeletedCount = 0,
                remoteDeletedCount = 0
            )
        }

        // Local is pristine default seed (Welcome / empty) and remote has notes -> adopt remote
        if (isDefaultSeedTabs(normLocal) && normRemote.isNotEmpty()) {
            val adopted = normRemote.mapIndexed { idx, t -> withStableId(t).copy(position = idx) }
            return NovaTabsMergeResult(
                mergedTabs = adopted,
                changedLocally = true,
                shouldPush = false,
                conflictCount = 0,
                remoteUpdatedCount = adopted.size,
                remoteAddedCount = adopted.size,
                localDeletedCount = 0,
                remoteDeletedCount = 0
            )
        }

        // Remote is empty
        if (normRemote.isEmpty()) {
            val hadBaseAndClean = !normBase.isNullOrEmpty() && !localDirty
            val shouldPush = if (hadBaseAndClean) {
                false
            } else {
                normLocal.isNotEmpty() && (!isDefaultSeedTabs(normLocal) || localDirty)
            }
            return NovaTabsMergeResult(
                mergedTabs = normLocal,
                changedLocally = false,
                shouldPush = shouldPush,
                conflictCount = 0,
                remoteUpdatedCount = 0,
                remoteAddedCount = 0,
                localDeletedCount = 0,
                remoteDeletedCount = 0
            )
        }

        // No prior base snapshot
        if (normBase == null) {
            if (!localDirty) {
                val adopted = normRemote.mapIndexed { idx, t -> withStableId(t).copy(position = idx) }
                return NovaTabsMergeResult(
                    mergedTabs = adopted,
                    changedLocally = localFp != remoteFp,
                    shouldPush = false,
                    conflictCount = 0,
                    remoteUpdatedCount = adopted.size,
                    remoteAddedCount = (adopted.size - normLocal.size).coerceAtLeast(0),
                    localDeletedCount = 0,
                    remoteDeletedCount = 0
                )
            }

            val remoteMap = normRemote.associateBy { normalizeTabKey(it.name) }
            val localMap = normLocal.associateBy { normalizeTabKey(it.name) }
            val keys = LinkedHashSet<String>()
            normRemote.forEach { keys.add(normalizeTabKey(it.name)) }
            normLocal.forEach { keys.add(normalizeTabKey(it.name)) }

            val merged = mutableListOf<NovaTab>()
            val conflictList = mutableListOf<NovaTabConflict>()
            var conflicts = 0
            var remoteUpdated = 0
            var remoteAdded = 0

            for (key in keys) {
                val r = remoteMap[key]
                val l = localMap[key]
                when {
                    r != null && l == null -> {
                        merged.add(withStableId(r))
                        remoteAdded += 1
                    }
                    l != null && r == null -> {
                        if (key == "welcome" && normRemote.isNotEmpty() && isDefaultSeedTabs(listOf(l))) {
                            continue
                        }
                        merged.add(l.copy(updatedAt = ""))
                    }
                    l != null && r != null -> {
                        when {
                            tabsContentEqual(l, r) -> merged.add(withStableId(r, l.id))
                            l.content.trim().isEmpty() -> {
                                merged.add(withStableId(r, l.id))
                                remoteUpdated += 1
                            }
                            r.content.trim().isEmpty() -> {
                                merged.add(l.copy(updatedAt = ""))
                            }
                            else -> {
                                val textMerge = mergeTextThreeWay("", l.content, r.content)
                                val resolvedLang = if (l.langId == NovaLanguage.TEXT.id) r.langId else l.langId
                                if (textMerge.hadConflict) {
                                    conflicts += 1
                                    conflictList.add(
                                        NovaTabConflict(
                                            tabId = l.id,
                                            tabName = l.name,
                                            langId = resolvedLang,
                                            localContent = l.content,
                                            remoteContent = r.content,
                                            mergedContent = textMerge.text
                                        )
                                    )
                                }
                                if (textMerge.text != l.content) remoteUpdated += 1
                                merged.add(
                                    l.copy(
                                        langId = resolvedLang,
                                        content = textMerge.text,
                                        savedContent = textMerge.text,
                                        updatedAt = ""
                                    )
                                )
                            }
                        }
                    }
                }
            }

            val finalTabs = normalizeTabs(merged)
            val finalFp = tabsFingerprint(finalTabs)
            return NovaTabsMergeResult(
                mergedTabs = finalTabs,
                changedLocally = finalFp != localFp,
                shouldPush = finalFp != remoteFp,
                conflictCount = conflicts,
                remoteUpdatedCount = remoteUpdated,
                remoteAddedCount = remoteAdded,
                localDeletedCount = 0,
                remoteDeletedCount = 0,
                conflicts = conflictList
            )
        }

        // Full 3-way merge with base, local, and remote
        val baseMap = normBase.associateBy { normalizeTabKey(it.name) }
        val localMap = normLocal.associateBy { normalizeTabKey(it.name) }
        val remoteMap = normRemote.associateBy { normalizeTabKey(it.name) }

        val remoteRenames = detectRenames(baseMap, remoteMap)
        val localRenames = detectRenames(baseMap, localMap)
        val remoteRenamesByNew = remoteRenames.entries.associate { (oldKey, newKey) -> newKey to oldKey }
        val localRenamesByNew = localRenames.entries.associate { (oldKey, newKey) -> newKey to oldKey }

        val orderedKeys = LinkedHashSet<String>()
        val primary = if (localDirty) normLocal else normRemote
        val secondary = if (localDirty) normRemote else normLocal
        primary.forEach { orderedKeys.add(normalizeTabKey(it.name)) }
        secondary.forEach { orderedKeys.add(normalizeTabKey(it.name)) }

        val merged = mutableListOf<NovaTab>()
        val conflictList = mutableListOf<NovaTabConflict>()
        var conflicts = 0
        var remoteUpdated = 0
        var remoteAdded = 0
        var localDeleted = 0
        var remoteDeleted = 0

        val consumedRemote = HashSet<String>()
        val consumedLocal = HashSet<String>()

        for (key in orderedKeys) {
            if (key in consumedRemote || key in consumedLocal) continue
            val b = baseMap[key]
            val l = localMap[key]
            val r = remoteMap[key]

            // Remote renamed tab while local left it unchanged (old key encountered first)
            if (b != null && l != null && r == null && key in remoteRenames) {
                val newRemoteKey = remoteRenames[key]!!
                val renamedRemote = remoteMap[newRemoteKey]
                if (renamedRemote != null && tabsContentEqual(b, l)) {
                    consumedRemote.add(newRemoteKey)
                    merged.add(withStableId(renamedRemote, l.id))
                    remoteUpdated += 1
                    continue
                }
            }

            // Remote renamed tab while local left it unchanged (new key encountered first)
            if (b == null && l == null && r != null && key in remoteRenamesByNew) {
                val oldKey = remoteRenamesByNew[key]!!
                val oldBase = baseMap[oldKey]
                val oldLocal = localMap[oldKey]
                if (oldBase != null && oldLocal != null && tabsContentEqual(oldBase, oldLocal)) {
                    consumedLocal.add(oldKey)
                    merged.add(withStableId(r, oldLocal.id))
                    remoteUpdated += 1
                    continue
                }
            }

            // Local renamed tab while remote left it unchanged (old key encountered first)
            if (b != null && l == null && r != null && key in localRenames) {
                val newLocalKey = localRenames[key]!!
                val renamedLocal = localMap[newLocalKey]
                if (renamedLocal != null && tabsContentEqual(b, r)) {
                    consumedLocal.add(newLocalKey)
                    merged.add(renamedLocal.copy(updatedAt = ""))
                    continue
                }
            }

            // Local renamed tab while remote left it unchanged (new key encountered first)
            if (b == null && l != null && r == null && key in localRenamesByNew) {
                val oldKey = localRenamesByNew[key]!!
                val oldBase = baseMap[oldKey]
                val oldRemote = remoteMap[oldKey]
                if (oldBase != null && oldRemote != null && tabsContentEqual(oldBase, oldRemote)) {
                    consumedRemote.add(oldKey)
                    merged.add(l.copy(updatedAt = ""))
                    continue
                }
            }

            when {
                b != null && l != null && r != null -> {
                    val localChanged = !tabsContentEqual(b, l)
                    val remoteIsTruncatedPrefix = b.content.length > NOTE_CELL_LIMIT &&
                        r.content.length == NOTE_CELL_LIMIT &&
                        b.content.startsWith(r.content)
                    val remoteChanged = !tabsContentEqual(b, r) && !remoteIsTruncatedPrefix
                    when {
                        remoteIsTruncatedPrefix -> merged.add(l.copy(updatedAt = if (localChanged) "" else r.updatedAt))
                        !localChanged && !remoteChanged -> merged.add(l.copy(updatedAt = r.updatedAt))
                        !localChanged && remoteChanged -> {
                            merged.add(withStableId(r, l.id))
                            remoteUpdated += 1
                        }
                        localChanged && !remoteChanged -> merged.add(l.copy(updatedAt = ""))
                        tabsContentEqual(l, r) -> merged.add(l.copy(updatedAt = r.updatedAt))
                        else -> {
                            val textMerge = mergeTextThreeWay(b.content, l.content, r.content)
                            val resolvedLang = if (l.langId == b.langId) r.langId else l.langId
                            val resolvedName = if (l.name == b.name) r.name else l.name
                            if (textMerge.hadConflict) {
                                conflicts += 1
                                conflictList.add(
                                    NovaTabConflict(
                                        tabId = l.id,
                                        tabName = resolvedName,
                                        langId = resolvedLang,
                                        localContent = l.content,
                                        remoteContent = r.content,
                                        mergedContent = textMerge.text
                                    )
                                )
                            }
                            if (textMerge.text != l.content) remoteUpdated += 1
                            merged.add(
                                l.copy(
                                    name = resolvedName,
                                    langId = resolvedLang,
                                    content = textMerge.text,
                                    savedContent = textMerge.text,
                                    updatedAt = ""
                                )
                            )
                        }
                    }
                }
                b == null && l == null && r != null -> {
                    merged.add(withStableId(r))
                    remoteAdded += 1
                }
                b == null && l != null && r == null -> {
                    merged.add(l.copy(updatedAt = ""))
                }
                b == null && l != null && r != null -> {
                    if (tabsContentEqual(l, r)) {
                        merged.add(withStableId(r, l.id))
                    } else {
                        val textMerge = mergeTextThreeWay("", l.content, r.content)
                        val resolvedLang = if (l.langId == NovaLanguage.TEXT.id) r.langId else l.langId
                        if (textMerge.hadConflict) {
                            conflicts += 1
                            conflictList.add(
                                NovaTabConflict(
                                    tabId = l.id,
                                    tabName = l.name,
                                    langId = resolvedLang,
                                    localContent = l.content,
                                    remoteContent = r.content,
                                    mergedContent = textMerge.text
                                )
                            )
                        }
                        if (textMerge.text != l.content) remoteUpdated += 1
                        merged.add(
                            l.copy(
                                langId = resolvedLang,
                                content = textMerge.text,
                                savedContent = textMerge.text,
                                updatedAt = ""
                            )
                        )
                    }
                }
                b != null && l == null && r != null -> {
                    if (tabsContentEqual(b, r)) {
                        localDeleted += 1
                    } else {
                        merged.add(withStableId(r))
                        remoteUpdated += 1
                    }
                }
                b != null && l != null && r == null -> {
                    if (tabsContentEqual(b, l)) {
                        remoteDeleted += 1
                    } else {
                        merged.add(l.copy(updatedAt = ""))
                    }
                }
            }
        }

        val finalTabs = if (merged.isNotEmpty()) {
            normalizeTabs(merged)
        } else {
            listOf(
                NovaTab(
                    id = UUID.randomUUID().toString(),
                    name = "Untitled 1",
                    content = "",
                    savedContent = "",
                    langId = NovaLanguage.TEXT.id,
                    position = 0
                )
            )
        }
        val finalFp = tabsFingerprint(finalTabs)

        return NovaTabsMergeResult(
            mergedTabs = finalTabs,
            changedLocally = finalFp != localFp,
            shouldPush = finalFp != remoteFp,
            conflictCount = conflicts,
            remoteUpdatedCount = remoteUpdated,
            remoteAddedCount = remoteAdded,
            localDeletedCount = localDeleted,
            remoteDeletedCount = remoteDeleted,
            conflicts = conflictList
        )
    }
}
