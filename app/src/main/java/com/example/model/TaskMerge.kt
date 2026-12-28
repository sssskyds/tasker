package com.example.model

import kotlinx.serialization.json.Json

/**
 * Three-way merge between the last synced Sheet content ("base"), the Sheet as it is now and the
 * tasks on this phone. Follows the same rules as the web app: edits to different columns are
 * combined, this device wins when both sides changed the same column, and a deletion is kept
 * unless the other side edited the task in the meantime.
 */
object TaskMerge {
    private const val CORE_COLS = 9
    private const val SEP = "\u001f"
    private val json = Json { ignoreUnknownKeys = true }

    /** Reads the stored Sheet rows. 2.3.1 and older, and 2.4.0 to 2.4.2, stored them without the Task ID. */
    fun parseRows(valuesJson: String): List<List<String>> =
        runCatching { json.decodeFromString<List<List<String>>>(valuesJson) }.getOrDefault(emptyList())

    /** True when the Sheet differs from what this phone last synced (ignoring the Updated column). */
    fun sheetChanged(baseJson: String, remote: List<List<String>>): Boolean {
        val base = parseRows(baseJson)
        if (base.size != remote.size) return true
        return base.indices.any { i ->
            val cols = if (base[i].size > CORE_COLS) CORE_COLS + 1 else CORE_COLS
            (0 until cols).any { c -> base[i].getOrElse(c) { "" } != remote[i].getOrElse(c) { "" } }
        }
    }

    fun core(t: TaskItem): List<String> = listOf(
        t.date, t.status, t.customer, t.project, t.ic, t.description, t.deliverables, t.priority, t.followUp
    ).let(::normalizeCore)

    private fun normalizeCore(cells: List<String>): List<String> = List(CORE_COLS) { i ->
        val raw = cells.getOrElse(i) { "" }.trim()
        if (i == 0 || i == 8) TaskDateUtils.normalizeIso(raw).ifEmpty { raw } else raw
    }

    fun sameContent(a: List<TaskItem>, b: List<TaskItem>): Boolean =
        a.map { core(it).joinToString(SEP) }.sorted() == b.map { core(it).joinToString(SEP) }.sorted()

    /** Stamps `updatedAt` on tasks that were added or changed, so other devices can see which copy is newer. */
    fun stampEdited(previous: List<TaskItem>, next: List<TaskItem>, nowIso: String): List<TaskItem> {
        val before = previous.associateBy { it.id }
        return next.map { t ->
            val old = before[t.id]
            if (old != null && core(old) == core(t)) t else t.copy(updatedAt = nowIso)
        }
    }

    private fun dataKey(c: List<String>) = c.joinToString(SEP)
    private fun fuzzyKey(c: List<String>) = listOf(c[0], c[2], c[3], c[4])
        .joinToString(SEP) { it.lowercase() }.takeIf { k -> k.any { it != SEP[0] } }.orEmpty()
    private fun descriptionKey(c: List<String>) = c[5].lowercase()
    private fun dedupKey(c: List<String>) =
        if (c[5].isEmpty()) dataKey(c) else listOf(c[0], c[2], c[3], c[4], c[5]).joinToString(SEP) { it.lowercase() }

    private val lookAlikeKeys: List<(List<String>) -> String> = listOf(::dataKey, ::fuzzyKey, ::descriptionKey)

    private class Row(var key: String, val core: List<String>)

    /** Gives rows with an empty key the key of the matching reference row; each one is used once. */
    private fun align(rows: List<Row>, reference: List<Row>, keyFns: List<(List<String>) -> String>) {
        val used = rows.mapTo(HashSet()) { it.key }
        for (keyOf in keyFns) {
            val available = HashMap<String, ArrayDeque<String>>()
            reference.forEach { ref ->
                val k = keyOf(ref.core)
                if (k.isNotEmpty() && ref.key.isNotEmpty() && ref.key !in used) {
                    available.getOrPut(k) { ArrayDeque() }.addLast(ref.key)
                }
            }
            rows.filter { it.key.isEmpty() }.forEach { row ->
                available[keyOf(row.core)]?.removeFirstOrNull()?.let {
                    row.key = it
                    used.add(it)
                }
            }
        }
    }

    fun merge(base: List<List<String>>, remote: List<TaskItem>, local: List<TaskItem>): List<TaskItem> {
        val localRows = local.map { Row(it.id, core(it)) }
        val localIds = local.mapTo(HashSet()) { it.id }

        val seen = HashSet<String>()
        val baseRows = base.map { cells ->
            val id = cells.getOrElse(9) { "" }.trim()
            Row(if (id.isNotEmpty() && seen.add(id)) id else "", normalizeCore(cells))
        }
        // Rows typed straight into the Sheet had no Task ID yet: each app then made up its own
        val hadNoId = baseRows.filter { it.key.isEmpty() }
        align(baseRows, localRows, lookAlikeKeys)
        baseRows.filter { it.key.isEmpty() }.forEachIndexed { i, r -> r.key = "base#$i" }
        val baseIds = baseRows.mapTo(HashSet()) { it.key }

        val remoteRows = remote.map { t ->
            Row(if (t.id in baseIds || t.id in localIds) t.id else "", core(t))
        }
        align(remoteRows, hadNoId, lookAlikeKeys)
        align(remoteRows, baseRows, listOf(::dataKey))
        align(remoteRows, localRows.filter { it.key !in baseIds }, listOf(::dedupKey))
        remoteRows.forEachIndexed { i, r -> if (r.key.isEmpty()) r.key = remote[i].id }

        val baseByKey = baseRows.associateBy({ it.key }, { it.core })
        val localByKey = local.associateBy { it.id }
        val remoteByKey = remoteRows.indices.associateBy({ remoteRows[it].key }, { remote[it] })

        val merged = (localByKey.keys + remoteByKey.keys).mapNotNull { key ->
            val b = baseByKey[key]
            val l = localByKey[key]
            val r = remoteByKey[key]
            when {
                l != null && r != null -> mergeOne(b, r, l)
                l != null -> l.takeIf { b == null || b != core(l) }
                r != null -> r.takeIf { b == null || b != core(r) }
                else -> null
            }
        }
        return merged.mapIndexed { i, t -> t.copy(sortOrder = i) }
    }

    /** The Sheet's Task ID is kept so that both devices end up using the same one. */
    private fun mergeOne(base: List<String>?, remote: TaskItem, local: TaskItem): TaskItem {
        val newest = maxOf(remote.updatedAt, local.updatedAt)
        val l = core(local)
        val r = core(remote)
        return when {
            l == r -> remote.copy(updatedAt = newest)
            // No shared history: the most recently edited copy wins
            base == null -> (if (remote.updatedAt > local.updatedAt && local.updatedAt.isNotBlank()) remote else local)
                .copy(id = remote.id)
            else -> {
                val c = List(CORE_COLS) { i -> if (l[i] == base[i]) r[i] else l[i] }
                local.copy(
                    id = remote.id,
                    date = c[0], status = c[1], customer = c[2], project = c[3], ic = c[4],
                    description = c[5], deliverables = c[6], priority = c[7], followUp = c[8],
                    updatedAt = newest
                )
            }
        }
    }
}
