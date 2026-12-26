package com.lipi.keyboard.clipboard

import android.content.ClipDescription
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build

/**
 * Persistent offline SQLite clipboard store with NO artificial cap on item count or text length.
 *
 * CursorWindow safety:
 * - List queries return ONLY lightweight metadata + compact preview (never full content).
 * - Full-text reads stream large entries in CHUNK_SIZE_CHARS chunks via SQLite SUBSTR(),
 *   preventing SQLiteBlobTooBigException even for multi-megabyte clips.
 */
class ClipboardDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val dbLock = Any()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_ITEMS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_CONTENT TEXT NOT NULL,
                $COL_PREVIEW TEXT NOT NULL,
                $COL_TOTAL_LENGTH INTEGER NOT NULL,
                $COL_CONTENT_HASH TEXT NOT NULL,
                $COL_CREATED_AT INTEGER NOT NULL,
                $COL_EXPIRES_AT INTEGER,
                $COL_IS_PINNED INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_clip_hash ON $TABLE_ITEMS($COL_CONTENT_HASH)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_clip_pinned_created ON $TABLE_ITEMS($COL_IS_PINNED DESC, $COL_CREATED_AT DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_clip_expires ON $TABLE_ITEMS($COL_IS_PINNED, $COL_EXPIRES_AT)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Schema version 1 — reserved for future migrations without dropping user clips.
    }

    /**
     * Deletes all expired unpinned entries. Safe to call on start, show, and panel open.
     * Pinned entries (is_pinned = 1) are NEVER auto-deleted.
     */
    fun deleteExpired(nowMs: Long = System.currentTimeMillis()): Int = synchronized(dbLock) {
        runCatching {
            writableDatabase.delete(
                TABLE_ITEMS,
                "$COL_IS_PINNED = 0 AND ($COL_EXPIRES_AT IS NULL OR $COL_EXPIRES_AT <= ?)",
                arrayOf(nowMs.toString())
            )
        }.getOrDefault(0)
    }

    /**
     * Saves text into clipboard history or promotes an existing duplicate to the top
     * and restarts its 24h expiry timer (preserving pin status if already pinned).
     */
    fun saveText(text: String, nowMs: Long = System.currentTimeMillis()): Long = synchronized(dbLock) {
        if (text.isEmpty()) return@synchronized -1L
        runCatching {
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.delete(
                    TABLE_ITEMS,
                    "$COL_IS_PINNED = 0 AND ($COL_EXPIRES_AT IS NULL OR $COL_EXPIRES_AT <= ?)",
                    arrayOf(nowMs.toString())
                )

                val hash = ClipboardLogic.computeContentHash(text)
                val existing = findExactMatch(db, hash, text)

                val rowId = if (existing != null) {
                    val values = ContentValues().apply {
                        put(COL_CREATED_AT, nowMs)
                        val nextExpiry = ClipboardLogic.computeExpiryMs(nowMs, existing.isPinned)
                        if (nextExpiry == null) {
                            putNull(COL_EXPIRES_AT)
                        } else {
                            put(COL_EXPIRES_AT, nextExpiry)
                        }
                    }
                    db.update(TABLE_ITEMS, values, "$COL_ID = ?", arrayOf(existing.id.toString()))
                    existing.id
                } else {
                    val values = ContentValues().apply {
                        put(COL_CONTENT, text)
                        put(COL_PREVIEW, ClipboardLogic.buildPreview(text))
                        put(COL_TOTAL_LENGTH, text.length)
                        put(COL_CONTENT_HASH, hash)
                        put(COL_CREATED_AT, nowMs)
                        put(COL_EXPIRES_AT, nowMs + ClipboardLogic.CLIP_EXPIRY_MS)
                        put(COL_IS_PINNED, 0)
                    }
                    db.insert(TABLE_ITEMS, null, values)
                }

                db.setTransactionSuccessful()
                rowId
            } finally {
                db.endTransaction()
            }
        }.getOrDefault(-1L)
    }

    /**
     * Returns all active (non-expired) clipboard metadata entries, pinned first then newest first.
     * Never reads the full content column into the CursorWindow.
     */
    fun getActiveEntries(nowMs: Long = System.currentTimeMillis()): List<ClipboardEntry> = synchronized(dbLock) {
        runCatching {
            val db = writableDatabase
            db.delete(
                TABLE_ITEMS,
                "$COL_IS_PINNED = 0 AND ($COL_EXPIRES_AT IS NULL OR $COL_EXPIRES_AT <= ?)",
                arrayOf(nowMs.toString())
            )
            val result = ArrayList<ClipboardEntry>()
            val cursor = db.query(
                TABLE_ITEMS,
                arrayOf(
                    COL_ID,
                    COL_PREVIEW,
                    COL_TOTAL_LENGTH,
                    COL_CREATED_AT,
                    COL_EXPIRES_AT,
                    COL_IS_PINNED,
                    COL_CONTENT_HASH
                ),
                "$COL_IS_PINNED = 1 OR $COL_EXPIRES_AT > ?",
                arrayOf(nowMs.toString()),
                null,
                null,
                "$COL_IS_PINNED DESC, $COL_CREATED_AT DESC, $COL_ID DESC"
            )
            cursor.use { c ->
                val idIdx = c.getColumnIndexOrThrow(COL_ID)
                val previewIdx = c.getColumnIndexOrThrow(COL_PREVIEW)
                val lenIdx = c.getColumnIndexOrThrow(COL_TOTAL_LENGTH)
                val createdIdx = c.getColumnIndexOrThrow(COL_CREATED_AT)
                val expiresIdx = c.getColumnIndexOrThrow(COL_EXPIRES_AT)
                val pinnedIdx = c.getColumnIndexOrThrow(COL_IS_PINNED)
                val hashIdx = c.getColumnIndexOrThrow(COL_CONTENT_HASH)
                while (c.moveToNext()) {
                    val isPinned = c.getInt(pinnedIdx) != 0
                    val expiresAt = if (c.isNull(expiresIdx)) null else c.getLong(expiresIdx)
                    result.add(
                        ClipboardEntry(
                            id = c.getLong(idIdx),
                            preview = c.getString(previewIdx).orEmpty(),
                            totalLength = c.getInt(lenIdx),
                            createdAtMs = c.getLong(createdIdx),
                            expiresAtMs = if (isPinned) null else expiresAt,
                            isPinned = isPinned,
                            contentHash = c.getString(hashIdx).orEmpty()
                        )
                    )
                }
            }
            ClipboardLogic.filterActive(result, nowMs)
        }.getOrDefault(emptyList())
    }

    /**
     * Reads the full text of an entry safely in chunks to avoid CursorWindow limits on huge texts.
     */
    fun getFullTextById(id: Long): String? = synchronized(dbLock) {
        runCatching {
            val db = readableDatabase
            val totalLen = queryContentLength(db, id) ?: return@runCatching null
            if (totalLen <= 0) return@runCatching ""
            if (totalLen <= ClipboardLogic.CHUNK_SIZE_CHARS) {
                return@runCatching queryContentChunk(db, id, 1, totalLen)
            }
            val sb = StringBuilder(totalLen)
            var offset1Based = 1
            while (offset1Based <= totalLen) {
                val chunk = queryContentChunk(db, id, offset1Based, ClipboardLogic.CHUNK_SIZE_CHARS)
                if (chunk.isNullOrEmpty()) break
                sb.append(chunk)
                offset1Based += chunk.length
            }
            sb.toString()
        }.getOrNull()
    }

    /**
     * Toggles pinned state. Unpinning starts a fresh 24-hour timer from [nowMs].
     */
    fun togglePin(id: Long, nowMs: Long = System.currentTimeMillis()): Boolean = synchronized(dbLock) {
        runCatching {
            val db = writableDatabase
            val currentPinned = db.query(
                TABLE_ITEMS,
                arrayOf(COL_IS_PINNED),
                "$COL_ID = ?",
                arrayOf(id.toString()),
                null,
                null,
                null
            ).use { c ->
                if (c.moveToFirst()) c.getInt(0) != 0 else return@runCatching false
            }
            val nextPinned = !currentPinned
            val values = ContentValues().apply {
                put(COL_IS_PINNED, if (nextPinned) 1 else 0)
                if (nextPinned) {
                    putNull(COL_EXPIRES_AT)
                } else {
                    put(COL_EXPIRES_AT, nowMs + ClipboardLogic.CLIP_EXPIRY_MS)
                }
            }
            db.update(TABLE_ITEMS, values, "$COL_ID = ?", arrayOf(id.toString())) > 0
        }.getOrDefault(false)
    }

    fun deleteById(id: Long): Boolean = synchronized(dbLock) {
        runCatching {
            writableDatabase.delete(TABLE_ITEMS, "$COL_ID = ?", arrayOf(id.toString())) > 0
        }.getOrDefault(false)
    }

    /**
     * Deletes all unpinned recent entries. Pinned entries are NEVER removed.
     */
    fun clearRecent(): Int = synchronized(dbLock) {
        runCatching {
            writableDatabase.delete(TABLE_ITEMS, "$COL_IS_PINNED = 0", null)
        }.getOrDefault(0)
    }

    private data class ExistingMatch(val id: Long, val isPinned: Boolean)

    private fun findExactMatch(db: SQLiteDatabase, hash: String, text: String): ExistingMatch? {
        val candidates = ArrayList<Triple<Long, Int, Boolean>>()
        db.query(
            TABLE_ITEMS,
            arrayOf(COL_ID, COL_TOTAL_LENGTH, COL_IS_PINNED),
            "$COL_CONTENT_HASH = ?",
            arrayOf(hash),
            null,
            null,
            null
        ).use { c ->
            while (c.moveToNext()) {
                candidates.add(Triple(c.getLong(0), c.getInt(1), c.getInt(2) != 0))
            }
        }
        for ((id, len, isPinned) in candidates) {
            if (len == text.length && contentMatchesChunked(db, id, text)) {
                return ExistingMatch(id = id, isPinned = isPinned)
            }
        }
        return null
    }

    private fun contentMatchesChunked(db: SQLiteDatabase, id: Long, expected: String): Boolean {
        val totalLen = expected.length
        if (totalLen <= ClipboardLogic.CHUNK_SIZE_CHARS) {
            return queryContentChunk(db, id, 1, totalLen) == expected
        }
        var index0 = 0
        while (index0 < totalLen) {
            val len = minOf(ClipboardLogic.CHUNK_SIZE_CHARS, totalLen - index0)
            val chunk = queryContentChunk(db, id, index0 + 1, len) ?: return false
            if (chunk.length != len || !expected.regionMatches(index0, chunk, 0, len)) {
                return false
            }
            index0 += len
        }
        return true
    }

    private fun queryContentLength(db: SQLiteDatabase, id: Long): Int? {
        return db.rawQuery(
            "SELECT LENGTH($COL_CONTENT) FROM $TABLE_ITEMS WHERE $COL_ID = ?",
            arrayOf(id.toString())
        ).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getInt(0) else null
        }
    }

    private fun queryContentChunk(db: SQLiteDatabase, id: Long, start1Based: Int, length: Int): String? {
        return db.rawQuery(
            "SELECT SUBSTR($COL_CONTENT, ?, ?) FROM $TABLE_ITEMS WHERE $COL_ID = ?",
            arrayOf(start1Based.toString(), length.toString(), id.toString())
        ).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
    }

    companion object {
        private const val DB_NAME = "lipi_clipboard.db"
        private const val DB_VERSION = 1

        private const val TABLE_ITEMS = "clipboard_items"
        private const val COL_ID = "id"
        private const val COL_CONTENT = "content"
        private const val COL_PREVIEW = "preview"
        private const val COL_TOTAL_LENGTH = "total_length"
        private const val COL_CONTENT_HASH = "content_hash"
        private const val COL_CREATED_AT = "created_at_ms"
        private const val COL_EXPIRES_AT = "expires_at_ms"
        private const val COL_IS_PINNED = "is_pinned"

        /**
         * Safely detects sensitive clipboard items (e.g., passwords copied from password managers)
         * across API 24..35 without referencing API-33-only fields on older devices.
         */
        fun isClipSensitive(description: ClipDescription?): Boolean {
            val extras = description?.extras ?: return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false)
            } else {
                extras.getBoolean("android.content.extra.IS_SENSITIVE", false)
            }
        }
    }
}
