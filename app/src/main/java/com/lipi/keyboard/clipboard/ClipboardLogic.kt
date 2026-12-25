package com.lipi.keyboard.clipboard

import java.security.MessageDigest

/**
 * Pure Kotlin clipboard domain logic (zero Android framework dependencies).
 * Shared between SQLite storage (ClipboardDatabaseHelper), UI (ClipboardPanelView),
 * and fast JVM unit tests.
 */
data class ClipboardEntry(
    val id: Long,
    val preview: String,
    val totalLength: Int,
    val createdAtMs: Long,
    val expiresAtMs: Long?,
    val isPinned: Boolean,
    val contentHash: String
)

object ClipboardLogic {

    /** 24 hours in milliseconds for automatic expiry of unpinned clips. */
    const val CLIP_EXPIRY_MS: Long = 24L * 60L * 60L * 1000L

    /** Maximum length of compact list preview stored alongside full content. */
    const val PREVIEW_MAX_CHARS: Int = 160

    /**
     * SQLite CursorWindow-safe chunk size (characters per SUBSTR query).
     * Even with 4-byte UTF-8 emojis or worst-case encoding, 16,000 chars stays
     * far below Android's ~2 MB CursorWindow limit.
     */
    const val CHUNK_SIZE_CHARS: Int = 16_000

    fun computeExpiryMs(nowMs: Long, isPinned: Boolean): Long? =
        if (isPinned) null else nowMs + CLIP_EXPIRY_MS

    fun isExpired(entry: ClipboardEntry, nowMs: Long): Boolean {
        if (entry.isPinned) return false
        val expires = entry.expiresAtMs ?: return true
        return expires <= nowMs
    }

    /**
     * Filters out expired unpinned items and sorts pinned items first (newest first),
     * followed by recent unpinned items (newest first).
     */
    fun filterActive(entries: List<ClipboardEntry>, nowMs: Long): List<ClipboardEntry> {
        return entries
            .filter { !isExpired(it, nowMs) }
            .sortedWith(
                compareByDescending<ClipboardEntry> { it.isPinned }
                    .thenByDescending { it.createdAtMs }
                    .thenByDescending { it.id }
            )
    }

    fun partitionPinnedAndRecent(
        entries: List<ClipboardEntry>,
        nowMs: Long
    ): Pair<List<ClipboardEntry>, List<ClipboardEntry>> {
        val active = filterActive(entries, nowMs)
        val pinned = active.filter { it.isPinned }
        val recent = active.filter { !it.isPinned }
        return pinned to recent
    }

    /**
     * Builds a clean, compact single-line preview without splitting surrogate pairs.
     */
    fun buildPreview(fullText: String, maxChars: Int = PREVIEW_MAX_CHARS): String {
        val trimmed = fullText.trim()
        if (trimmed.isEmpty()) return ""
        val sb = StringBuilder(minOf(trimmed.length, maxChars + 2))
        var lastWasSpace = false
        var i = 0
        while (i < trimmed.length && sb.length < maxChars) {
            val ch = trimmed[i]
            if (ch == '\n' || ch == '\r' || ch == '\t' || ch == ' ') {
                if (!lastWasSpace && sb.isNotEmpty()) {
                    sb.append(' ')
                    lastWasSpace = true
                }
                i++
            } else if (Character.isHighSurrogate(ch) && i + 1 < trimmed.length && Character.isLowSurrogate(trimmed[i + 1])) {
                if (sb.length + 2 > maxChars) break
                sb.append(ch)
                sb.append(trimmed[i + 1])
                lastWasSpace = false
                i += 2
            } else {
                sb.append(ch)
                lastWasSpace = false
                i++
            }
        }
        val truncated = i < trimmed.length
        return if (truncated) sb.toString().trimEnd() + "…" else sb.toString().trimEnd()
    }

    /**
     * Returns true when a clip must NOT be stored (password field, sensitive flag, or empty).
     */
    fun shouldSkipCapture(
        isPasswordField: Boolean,
        isSensitiveClip: Boolean,
        text: String
    ): Boolean = isPasswordField || isSensitiveClip || text.isEmpty()

    /**
     * Human-readable remaining time for unpinned items (empty for pinned items).
     */
    fun formatTimeLeft(expiresAtMs: Long?, nowMs: Long): String {
        if (expiresAtMs == null) return ""
        val remainingMs = expiresAtMs - nowMs
        if (remainingMs <= 0L) return "Expired"
        val totalMinutes = remainingMs / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours >= 1L && minutes > 0L -> "${hours}h ${minutes}m left"
            hours >= 1L -> "${hours}h left"
            totalMinutes >= 1L -> "${totalMinutes}m left"
            else -> "<1m left"
        }
    }

    /**
     * SHA-256 hex digest used to index and deduplicate arbitrarily long texts efficiently.
     */
    fun computeContentHash(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
        val hexChars = CharArray(digest.size * 2)
        val digits = "0123456789abcdef"
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }

    /**
     * Pure reference transition for inserting/promoting a clip (no duplicates, moves to top, restarts timer).
     * Mirrors the exact SQLite behavior for deterministic unit testing.
     */
    fun upsertEntry(
        existing: List<ClipboardEntry>,
        text: String,
        nowMs: Long,
        nextIdProvider: () -> Long
    ): List<ClipboardEntry> {
        if (text.isEmpty()) return filterActive(existing, nowMs)
        val active = filterActive(existing, nowMs)
        val hash = computeContentHash(text)
        val match = active.firstOrNull { it.contentHash == hash && it.totalLength == text.length }
        return if (match != null) {
            val updated = match.copy(
                createdAtMs = nowMs,
                expiresAtMs = computeExpiryMs(nowMs, match.isPinned)
            )
            filterActive(active.filterNot { it.id == match.id } + updated, nowMs)
        } else {
            val added = ClipboardEntry(
                id = nextIdProvider(),
                preview = buildPreview(text),
                totalLength = text.length,
                createdAtMs = nowMs,
                expiresAtMs = computeExpiryMs(nowMs, isPinned = false),
                isPinned = false,
                contentHash = hash
            )
            filterActive(active + added, nowMs)
        }
    }

    /**
     * Pure reference transition for toggling pin state.
     * Pinning clears expiry; unpinning starts a fresh 24-hour timer.
     */
    fun togglePin(entries: List<ClipboardEntry>, id: Long, nowMs: Long): List<ClipboardEntry> {
        val updated = entries.map { entry ->
            if (entry.id == id) {
                val nowPinned = !entry.isPinned
                entry.copy(
                    isPinned = nowPinned,
                    expiresAtMs = computeExpiryMs(nowMs, nowPinned)
                )
            } else {
                entry
            }
        }
        return filterActive(updated, nowMs)
    }

    /**
     * Pure reference transition for "Clear recent" — never deletes pinned entries.
     */
    fun clearRecent(entries: List<ClipboardEntry>, nowMs: Long): List<ClipboardEntry> {
        return filterActive(entries.filter { it.isPinned }, nowMs)
    }
}
