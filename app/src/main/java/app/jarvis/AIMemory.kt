package app.jarvis

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Locale

data class AIMemoryEntry(
    val id: Long,
    val owner: String,
    val kind: String,
    val content: String,
    val importance: Int,
    val updatedAt: Long
)

data class AIMemoryRequest(
    val owner: String,
    val content: String
)

/**
 * Persistent on-device memory shared by all VELOCITY AI identities.
 *
 * Short structured memories live in SQLite and are indexed with built-in FTS4.
 * Large notes, documents and project files stay in the existing Vault; this
 * database stores compact memories and their searchable text, not duplicate files.
 */
class AIMemory(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE memories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                owner TEXT NOT NULL,
                kind TEXT NOT NULL,
                content TEXT NOT NULL,
                source TEXT NOT NULL,
                importance INTEGER NOT NULL DEFAULT 3,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                UNIQUE(owner, kind, content)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE VIRTUAL TABLE memories_fts USING fts4(content)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema changes must migrate existing memories, never silently erase them.
    }

    fun remember(
        content: String,
        owner: String = SHARED_OWNER,
        kind: String = "note",
        source: String = "explicit_user_request",
        importance: Int = 4
    ): Long {
        val clean = content.trim().replace(Regex("[ ]+"), " ").take(MAX_MEMORY_CHARS)
        require(clean.isNotBlank()) { "Memory content cannot be empty." }

        val safeOwner = if (owner == SHARED_OWNER || AIProfile.profiles.any { it.id == owner }) owner else SHARED_OWNER
        val safeKind = kind.trim().lowercase(Locale.ROOT).take(40).ifBlank { "note" }
        val safeSource = source.trim().take(80).ifBlank { "user" }
        val priority = importance.coerceIn(1, 5)
        val now = System.currentTimeMillis()
        val db = writableDatabase

        db.beginTransaction()
        try {
            val existingId = db.rawQuery(
                "SELECT id FROM memories WHERE owner = ? AND kind = ? AND content = ? LIMIT 1",
                arrayOf(safeOwner, safeKind, clean)
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }

            val id = if (existingId != null) {
                val values = ContentValues().apply {
                    put("source", safeSource)
                    put("importance", priority)
                    put("updated_at", now)
                }
                db.update("memories", values, "id = ?", arrayOf(existingId.toString()))
                existingId
            } else {
                val values = ContentValues().apply {
                    put("owner", safeOwner)
                    put("kind", safeKind)
                    put("content", clean)
                    put("source", safeSource)
                    put("importance", priority)
                    put("created_at", now)
                    put("updated_at", now)
                }
                db.insertOrThrow("memories", null, values)
            }

            db.delete("memories_fts", "rowid = ?", arrayOf(id.toString()))
            db.execSQL(
                "INSERT INTO memories_fts(rowid, content) VALUES(?, ?)",
                arrayOf(id, clean)
            )
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Returns relevant shared memories plus memories owned by the active AI.
     * FTS narrows the candidate set; lightweight ranking favours term overlap,
     * importance and recency. No embedding model or network call is required.
     */
    fun search(query: String, activeOwner: String, limit: Int = 6): List<AIMemoryEntry> {
        val terms = AIMemorySearch.terms(query)
        if (terms.isEmpty()) return emptyList()

        val owner = if (AIProfile.profiles.any { it.id == activeOwner }) activeOwner else AIProfile.JARVIS.id
        val match = terms.joinToString(" OR ") { "${it.replace("\"", "")}" }
        val candidates = mutableListOf<AIMemoryEntry>()

        readableDatabase.rawQuery(
            """
            SELECT m.id, m.owner, m.kind, m.content, m.importance, m.updated_at
            FROM memories_fts f
            JOIN memories m ON m.id = f.rowid
            WHERE memories_fts MATCH ?
              AND (m.owner = ? OR m.owner = ?)
            LIMIT 80
            """.trimIndent(),
            arrayOf(match, SHARED_OWNER, owner)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                candidates += AIMemoryEntry(
                    id = cursor.getLong(0),
                    owner = cursor.getString(1),
                    kind = cursor.getString(2),
                    content = cursor.getString(3),
                    importance = cursor.getInt(4),
                    updatedAt = cursor.getLong(5)
                )
            }
        }

        val now = System.currentTimeMillis()
        return candidates
            .distinctBy { it.id }
            .sortedByDescending { entry ->
                val text = entry.content.lowercase(Locale.ROOT)
                val overlap = terms.count { text.contains(it) }
                val ageDays = ((now - entry.updatedAt).coerceAtLeast(0L) / DAY_MS).toDouble()
                overlap * 100.0 + entry.importance * 12.0 + 8.0 / (1.0 + ageDays)
            }
            .take(limit.coerceIn(1, 20))
    }

    fun recent(activeOwner: String, limit: Int = 30): List<AIMemoryEntry> {
        val owner = if (AIProfile.profiles.any { it.id == activeOwner }) activeOwner else AIProfile.JARVIS.id
        val result = mutableListOf<AIMemoryEntry>()
        readableDatabase.rawQuery(
            """
            SELECT id, owner, kind, content, importance, updated_at
            FROM memories
            WHERE owner = ? OR owner = ?
            ORDER BY updated_at DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(SHARED_OWNER, owner, limit.coerceIn(1, 100).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += AIMemoryEntry(
                    cursor.getLong(0),
                    cursor.getString(1),
                    cursor.getString(2),
                    cursor.getString(3),
                    cursor.getInt(4),
                    cursor.getLong(5)
                )
            }
        }
        return result
    }

    fun forget(id: Long): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("memories_fts", "rowid = ?", arrayOf(id.toString()))
            val deleted = db.delete("memories", "id = ?", arrayOf(id.toString())) > 0
            db.setTransactionSuccessful()
            return deleted
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        const val SHARED_OWNER = "shared"
        private const val DATABASE_NAME = "velocity_ai_memory.db"
        private const val DATABASE_VERSION = 1
        private const val MAX_MEMORY_CHARS = 20_000
        private const val DAY_MS = 86_400_000.0

        /** Explicit commands only; ordinary uses of the word "remember" are not captured. */
        fun parseRememberCommand(text: String): AIMemoryRequest? {
            val command = text.trim()
            val specialist = Regex(
                """^(?:please )?remember for (jarvis|ultron|edith|friday|ava|vision)[ ]*[:,—-][ ]*(.+)$""",
                RegexOption.IGNORE_CASE
            ).matchEntire(command)

            if (specialist != null) {
                return AIMemoryRequest(
                    owner = specialist.groupValues[1].lowercase(Locale.ROOT),
                    content = specialist.groupValues[2].trim()
                ).takeIf { it.content.isNotBlank() }
            }

            val shared = Regex(
                """^(?:please )?remember that[ ]+(.+)$""",
                RegexOption.IGNORE_CASE
            ).matchEntire(command) ?: Regex(
                """^save to memory:[ ]*(.+)$""",
                RegexOption.IGNORE_CASE
            ).matchEntire(command) ?: return null

            return AIMemoryRequest(SHARED_OWNER, shared.groupValues[1].trim())
                .takeIf { it.content.isNotBlank() }
        }
    }
}

/** Query tokenisation is kept pure so it can be unit-tested without opening Android SQLite. */
object AIMemorySearch {
    private val stopWords = setOf(
        "the", "and", "that", "what", "when", "where", "which", "with", "from",
        "about", "have", "does", "did", "can", "could", "would", "should", "please",
        "tell", "show", "remember", "you", "your", "for", "are", "was", "were",
        "this", "these", "those", "my", "our", "their", "how", "why", "who",
        "a", "an", "is", "to", "of", "in", "on", "at", "it", "i", "me", "we",
        "us", "be", "do", "as", "or", "if", "then", "also", "just"
    )

    fun terms(query: String): List<String> =
        Regex("[\\p{L}\\p{N}_]{2,}")
            .findAll(query.lowercase(Locale.ROOT))
            .map { it.value }
            .filterNot { it in stopWords }
            .distinct()
            .take(12)
            .toList()
}
