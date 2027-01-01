package app.openrt.nativeapp

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Escapes user text for a SQLite LIKE pattern using `!` as the explicit escape character. */
internal fun escapeLikePattern(value: String): String =
    value.replace("!", "!!").replace("%", "!%").replace("_", "!_")

/**
 * Normalizes a free-text query for SQLite FTS5 MATCH syntax:
 * keeps alphanumeric tokens, quotes each token safely, and joins them with AND.
 */
private val FTS_OPERATORS = setOf("and", "or", "not", "near")

internal fun sanitizeFtsQuery(value: String): String {
    val tokens = Regex("[\\p{L}\\p{N}_]+")
        .findAll(value.trim().take(300))
        .map { it.value }
        .filter { it.length >= 2 && it.lowercase() !in FTS_OPERATORS }
        .distinct()
        .take(8)
        .toList()
    if (tokens.isEmpty()) return ""
    return tokens.joinToString(" ") { "\"$it\"*" }
}

internal data class ConversationSummary(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val messageCount: Int,
    val pinned: Boolean = false,
    val titleCustom: Boolean = false
)

/**
 * Lightweight native SQLite store (v4) for persistent multi-conversation history and local memories.
 * Features pinned ordering, preserved custom titles, optional FTS5 full-text search with LIKE fallback,
 * in-memory append optimization, and versioned/verified backup via BackupManager.
 */
internal class ConversationStore(context: Context) : AgentHistoryPort,
    SQLiteOpenHelper(context.applicationContext, "openrt_conversations.db", null, 4) {

    private val lastSavedCache = ConcurrentHashMap<String, List<ChatMsg>>()
    @Volatile private var ftsAvailable: Boolean = true
    // Não usar o monitor do próprio helper: getWritableDatabase() também o usa (risco de deadlock).
    private val writeLock = Any()

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE conversations (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                pinned INTEGER NOT NULL DEFAULT 0,
                title_custom INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                conversation_id TEXT NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                tool_logs TEXT NOT NULL DEFAULT '[]',
                created_at INTEGER NOT NULL,
                FOREIGN KEY(conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_messages_convo ON messages(conversation_id, id)")
        createMemoriesTable(db)
        createFtsTableAndTriggers(db)
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean =
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0 && cursor.getString(nameIdx) == column) return true
            }
            false
        }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        ftsAvailable = runCatching {
            db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='messages_fts'",
                null
            ).use { it.moveToFirst() }
        }.onFailure { AppLog.e("Banco", "Falha ao verificar a busca FTS", it) }.getOrDefault(false)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createMemoriesTable(db)
        }
        if (oldVersion < 3 && !hasColumn(db, "conversations", "pinned")) {
            db.execSQL("ALTER TABLE conversations ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 4) {
            if (!hasColumn(db, "conversations", "title_custom")) {
                db.execSQL("ALTER TABLE conversations ADD COLUMN title_custom INTEGER NOT NULL DEFAULT 0")
            }
            if (!hasColumn(db, "memories", "category")) {
                db.execSQL("ALTER TABLE memories ADD COLUMN category TEXT NOT NULL DEFAULT 'geral'")
            }
            createFtsTableAndTriggers(db, backfill = true)
        }
    }

    private fun createMemoriesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS memories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                text TEXT NOT NULL UNIQUE,
                saved_at INTEGER NOT NULL,
                category TEXT NOT NULL DEFAULT 'geral'
            )
            """.trimIndent()
        )
    }

    private fun createFtsTableAndTriggers(db: SQLiteDatabase, backfill: Boolean = false) {
        val ok = runCatching {
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS messages_fts
                USING fts5(content, content='messages', content_rowid='id')
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS messages_ai AFTER INSERT ON messages BEGIN
                    INSERT INTO messages_fts(rowid, content) VALUES (new.id, new.content);
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS messages_ad AFTER DELETE ON messages BEGIN
                    INSERT INTO messages_fts(messages_fts, rowid, content) VALUES('delete', old.id, old.content);
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS messages_au AFTER UPDATE ON messages BEGIN
                    INSERT INTO messages_fts(messages_fts, rowid, content) VALUES('delete', old.id, old.content);
                    INSERT INTO messages_fts(rowid, content) VALUES (new.id, new.content);
                END
                """.trimIndent()
            )
            if (backfill) {
                db.execSQL("INSERT INTO messages_fts(messages_fts) VALUES('rebuild')")
            }
        }.isSuccess
        ftsAvailable = ok
    }

    fun newConversationId(): String = UUID.randomUUID().toString()

    /** Serializado: gravações simultâneas duplicariam mensagens no modo de acréscimo. */
    fun saveConversation(conversationId: String, messages: List<ChatMsg>) {
        synchronized(writeLock) { saveConversationLocked(conversationId, messages) }
    }

    private fun saveConversationLocked(conversationId: String, messages: List<ChatMsg>) {
        if (messages.isEmpty()) return
        val cached = lastSavedCache[conversationId]
        if (cached == messages) return

        val now = System.currentTimeMillis()
        val firstUser = messages.firstOrNull { it.role == "user" }?.content.orEmpty()
        val autoTitle = firstUser.lineSequence().firstOrNull()?.trim()?.take(60).orEmpty()
            .ifBlank { "Nova conversa" }

        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = cached ?: loadMessagesFromDb(db, conversationId)
            if (existing == messages) {
                lastSavedCache[conversationId] = messages.map { it.copy(toolLogs = it.toolLogs.toList()) }
                db.setTransactionSuccessful()
                return
            }
            val isAppendOnly = existing.isNotEmpty() &&
                messages.size > existing.size &&
                messages.subList(0, existing.size) == existing

            val isCustomTitle = isTitleCustom(db, conversationId)
            val header = ContentValues().apply {
                put("id", conversationId)
                if (!isCustomTitle) {
                    put("title", autoTitle)
                }
                put("updated_at", now)
            }
            if (db.update("conversations", header, "id = ?", arrayOf(conversationId)) == 0) {
                header.put("title", autoTitle)
                header.put("title_custom", 0)
                db.insertOrThrow("conversations", null, header)
            }

            val startIndex = if (isAppendOnly) {
                existing.size
            } else {
                db.delete("messages", "conversation_id = ?", arrayOf(conversationId))
                0
            }

            for (idx in startIndex until messages.size) {
                val msg = messages[idx]
                val row = ContentValues().apply {
                    put("conversation_id", conversationId)
                    put("role", msg.role)
                    put("content", msg.content)
                    put("tool_logs", JSONArray(msg.toolLogs).toString())
                    put("created_at", now + idx)
                }
                db.insert("messages", null, row)
            }
            lastSavedCache[conversationId] = messages.map { it.copy(toolLogs = it.toolLogs.toList()) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun isTitleCustom(db: SQLiteDatabase, conversationId: String): Boolean {
        return db.rawQuery(
            "SELECT title_custom FROM conversations WHERE id = ?",
            arrayOf(conversationId)
        ).use { cursor ->
            cursor.moveToFirst() && cursor.getInt(0) == 1
        }
    }

    fun setPinned(conversationId: String, pinned: Boolean) {
        synchronized(writeLock) {
            val values = ContentValues().apply { put("pinned", if (pinned) 1 else 0) }
            writableDatabase.update("conversations", values, "id = ?", arrayOf(conversationId))
        }
    }

    fun renameConversation(conversationId: String, newTitle: String): Boolean {
        val cleaned = newTitle.trim().replace('\n', ' ').take(80)
        if (cleaned.isBlank()) return false
        synchronized(writeLock) {
            val values = ContentValues().apply {
                put("title", cleaned)
                put("title_custom", 1)
            }
            return writableDatabase.update("conversations", values, "id = ?", arrayOf(conversationId)) > 0
        }
    }

    fun listConversations(limit: Int = 50): List<ConversationSummary> {
        val out = mutableListOf<ConversationSummary>()
        val sql = """
            SELECT c.id, c.title, c.updated_at, COUNT(m.id) AS msg_count, c.pinned, c.title_custom
            FROM conversations c
            LEFT JOIN messages m ON m.conversation_id = c.id
            GROUP BY c.id
            ORDER BY c.pinned DESC, c.updated_at DESC
            LIMIT ?
        """.trimIndent()
        readableDatabase.rawQuery(sql, arrayOf(limit.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                out += ConversationSummary(
                    id = cursor.getString(0),
                    title = cursor.getString(1),
                    updatedAt = cursor.getLong(2),
                    messageCount = cursor.getInt(3),
                    pinned = cursor.getInt(4) == 1,
                    titleCustom = cursor.getInt(5) == 1
                )
            }
        }
        return out
    }

    fun loadMessages(conversationId: String): List<ChatMsg> =
        loadMessagesFromDb(readableDatabase, conversationId).also {
            synchronized(writeLock) { lastSavedCache[conversationId] = it }
        }

    private fun loadMessagesFromDb(db: SQLiteDatabase, conversationId: String): List<ChatMsg> {
        val out = mutableListOf<ChatMsg>()
        db.rawQuery(
            "SELECT role, content, tool_logs FROM messages WHERE conversation_id = ? ORDER BY id ASC",
            arrayOf(conversationId)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val logsJson = runCatching { JSONArray(cursor.getString(2)) }.getOrElse { JSONArray() }
                val logs = (0 until logsJson.length()).mapNotNull { logsJson.optString(it).takeIf { s -> s.isNotBlank() } }
                out += ChatMsg(cursor.getString(0), cursor.getString(1), logs)
            }
        }
        return out
    }

    fun deleteConversation(conversationId: String) {
        synchronized(writeLock) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                // Exclui messages explicitamente antes de conversations para disparar o trigger messages_ad do FTS5
                db.delete("messages", "conversation_id = ?", arrayOf(conversationId))
                db.delete("conversations", "id = ?", arrayOf(conversationId))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            lastSavedCache.remove(conversationId)
        }
    }

    override fun searchMessages(query: String, limit: Int): List<Pair<String, String>> {
        val q = query.trim().take(500)
        if (q.isBlank()) return emptyList()
        val safeLimit = limit.coerceIn(1, 100)

        if (ftsAvailable) {
            val ftsQuery = sanitizeFtsQuery(q)
            if (ftsQuery.isNotBlank()) {
                val ftsResult = runCatching {
                    val out = mutableListOf<Pair<String, String>>()
                    readableDatabase.rawQuery(
                        """
                        SELECT c.title, m.content
                        FROM messages_fts f
                        INNER JOIN messages m ON m.id = f.rowid
                        INNER JOIN conversations c ON c.id = m.conversation_id
                        WHERE messages_fts MATCH ?
                        ORDER BY bm25(messages_fts), m.created_at DESC
                        LIMIT ?
                        """.trimIndent(),
                        arrayOf(ftsQuery, safeLimit.toString())
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            out += cursor.getString(0) to cursor.getString(1)
                        }
                    }
                    out
                }
                if (ftsResult.isSuccess) {
                    return ftsResult.getOrThrow()
                } else {
                    ftsAvailable = false
                }
            }
        }

        val pattern = "%${escapeLikePattern(q)}%"
        val out = mutableListOf<Pair<String, String>>()
        readableDatabase.rawQuery(
            """
            SELECT c.title, m.content
            FROM messages m
            INNER JOIN conversations c ON c.id = m.conversation_id
            WHERE m.content LIKE ? ESCAPE '!' OR c.title LIKE ? ESCAPE '!'
            ORDER BY m.created_at DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(pattern, pattern, safeLimit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += cursor.getString(0) to cursor.getString(1)
            }
        }
        return out
    }

    fun saveMemory(
        text: String,
        savedAt: Long = System.currentTimeMillis(),
        maxItems: Int = 100,
        category: String = "geral"
    ): Boolean {
        val normalized = text.trim().take(2000)
        val safeMaxItems = maxItems.coerceIn(1, 1000)
        val normalizedCategory = category.trim().lowercase().take(40).ifBlank { "geral" }
        if (normalized.isBlank()) return false
        synchronized(writeLock) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                val values = ContentValues().apply {
                    put("text", normalized)
                    put("saved_at", savedAt)
                    put("category", normalizedCategory)
                }
                val rowId = db.insertWithOnConflict("memories", null, values, SQLiteDatabase.CONFLICT_IGNORE)
                db.execSQL(
                    """
                    DELETE FROM memories
                    WHERE id NOT IN (
                        SELECT id FROM memories ORDER BY saved_at DESC, id DESC LIMIT ?
                    )
                    """.trimIndent(),
                    arrayOf(safeMaxItems.toString())
                )
                db.setTransactionSuccessful()
                return rowId != -1L
            } finally {
                db.endTransaction()
            }
        }
    }

    fun listMemories(): List<String> {
        val out = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT text FROM memories ORDER BY saved_at ASC, id ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val text = cursor.getString(0).orEmpty().trim()
                if (text.isNotBlank()) out += text
            }
        }
        return out
    }

    fun listMemoriesWithCategory(category: String? = null): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        val sql = if (category.isNullOrBlank()) {
            "SELECT text, category FROM memories ORDER BY saved_at ASC, id ASC"
        } else {
            "SELECT text, category FROM memories WHERE LOWER(category) = LOWER(?) ORDER BY saved_at ASC, id ASC"
        }
        val args = if (category.isNullOrBlank()) null else arrayOf(category.trim())
        readableDatabase.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                val text = cursor.getString(0).orEmpty().trim()
                val cat = cursor.getString(1).orEmpty().ifBlank { "geral" }
                if (text.isNotBlank()) out += text to cat
            }
        }
        return out
    }

    fun deleteMemory(text: String): Boolean {
        val normalized = text.trim()
        if (normalized.isBlank()) return false
        synchronized(writeLock) {
            return writableDatabase.delete("memories", "text = ?", arrayOf(normalized)) > 0
        }
    }

    fun updateMemory(oldText: String, newText: String, category: String = "geral"): Boolean {
        val cleanedOld = oldText.trim()
        val cleanedNew = newText.trim().take(2000)
        val cleanedCat = category.trim().lowercase().take(40).ifBlank { "geral" }
        if (cleanedOld.isBlank() || cleanedNew.isBlank()) return false
        synchronized(writeLock) {
            val values = ContentValues().apply {
                put("text", cleanedNew)
                put("category", cleanedCat)
                put("saved_at", System.currentTimeMillis())
            }
            return runCatching {
                writableDatabase.update("memories", values, "text = ?", arrayOf(cleanedOld)) > 0
            }.getOrDefault(false)
        }
    }

    fun forgetMemories(query: String): Int {
        val q = query.trim().take(500)
        if (q.isBlank()) return 0
        synchronized(writeLock) {
            val db = writableDatabase
            if (q.equals("all", ignoreCase = true)) {
                return db.delete("memories", null, null)
            }
            val pattern = "%${escapeLikePattern(q)}%"
            return db.delete("memories", "LOWER(text) LIKE LOWER(?) ESCAPE '!'", arrayOf(pattern))
        }
    }

    /** Finds distinct conversation IDs matching either title or message content (FTS5 with LIKE fallback). */
    fun findConversationIdsMatching(query: String, limit: Int = 30): Set<String> {
        val q = query.trim().take(200)
        if (q.isBlank()) return emptySet()
        val safeLimit = limit.coerceIn(1, 100)
        if (ftsAvailable) {
            val ftsQuery = sanitizeFtsQuery(q)
            if (ftsQuery.isNotBlank()) {
                val ftsHits = runCatching {
                    val ids = linkedSetOf<String>()
                    readableDatabase.rawQuery(
                        """
                        SELECT DISTINCT m.conversation_id
                        FROM messages_fts f
                        INNER JOIN messages m ON m.id = f.rowid
                        WHERE messages_fts MATCH ?
                        LIMIT ?
                        """.trimIndent(),
                        arrayOf(ftsQuery, safeLimit.toString())
                    ).use { c ->
                        while (c.moveToNext()) ids += c.getString(0)
                    }
                    ids
                }.getOrNull()
                if (ftsHits != null) return ftsHits
            }
        }
        val pattern = "%${escapeLikePattern(q)}%"
        val ids = linkedSetOf<String>()
        readableDatabase.rawQuery(
            """
            SELECT DISTINCT c.id
            FROM conversations c
            LEFT JOIN messages m ON m.conversation_id = c.id
            WHERE c.title LIKE ? ESCAPE '!' OR m.content LIKE ? ESCAPE '!'
            LIMIT ?
            """.trimIndent(),
            arrayOf(pattern, pattern, safeLimit.toString())
        ).use { c ->
            while (c.moveToNext()) ids += c.getString(0)
        }
        return ids
    }

    /** Conversas e memórias em JSON v2 (com SHA-256). Chaves de API nunca entram. */
    fun exportBackup(passphrase: String? = null): String {
        val db = readableDatabase
        val convos = JSONArray()
        db.rawQuery("SELECT id, title, updated_at, pinned, title_custom FROM conversations", null).use { c ->
            while (c.moveToNext()) {
                val msgs = JSONArray()
                loadMessagesFromDb(db, c.getString(0)).forEach {
                    msgs.put(JSONObject().put("role", it.role).put("content", it.content).put("logs", JSONArray(it.toolLogs)))
                }
                convos.put(
                    JSONObject()
                        .put("id", c.getString(0))
                        .put("title", c.getString(1))
                        .put("updatedAt", c.getLong(2))
                        .put("pinned", c.getInt(3))
                        .put("titleCustom", c.getInt(4))
                        .put("messages", msgs)
                )
            }
        }
        val memoriesJson = JSONArray().apply {
            listMemoriesWithCategory().forEach { (text, cat) ->
                put(JSONObject().put("text", text).put("category", cat))
            }
        }
        val plain = BackupManager.buildEnvelope(convos, memoriesJson)
        return if (!passphrase.isNullOrBlank()) BackupManager.encrypt(plain, passphrase) else plain
    }

    /** Só acrescenta: o que já existe no aparelho não é alterado. Suporta backups v1 e v2. */
    fun importBackup(json: String, passphrase: String? = null): Int {
        val verified = BackupManager.parseAndVerify(json, passphrase)
        val convos = verified.getJSONArray("conversations")
        synchronized(writeLock) {
            val db = writableDatabase
            var added = 0
            db.beginTransaction()
            try {
                for (i in 0 until convos.length()) {
                    val c = convos.getJSONObject(i)
                    val id = c.getString("id")
                    val header = ContentValues().apply {
                        put("id", id)
                        put("title", c.getString("title"))
                        put("updated_at", c.getLong("updatedAt"))
                        put("pinned", if (c.optInt("pinned") == 1) 1 else 0)
                        put("title_custom", if (c.optInt("titleCustom") == 1) 1 else 0)
                    }
                    if (db.insertWithOnConflict("conversations", null, header, SQLiteDatabase.CONFLICT_IGNORE) == -1L) continue
                    val msgs = c.getJSONArray("messages")
                    for (j in 0 until msgs.length()) {
                        val m = msgs.getJSONObject(j)
                        db.insertOrThrow("messages", null, ContentValues().apply {
                            put("conversation_id", id)
                            put("role", m.getString("role").also { require(it == "user" || it == "assistant") })
                            put("content", m.getString("content"))
                            put("tool_logs", (m.optJSONArray("logs") ?: JSONArray()).toString())
                            put("created_at", c.getLong("updatedAt") + j)
                        })
                    }
                    added++
                }
                val memories = verified.optJSONArray("memories") ?: JSONArray()
                var count = listMemories().size
                for (i in 0 until memories.length()) {
                    if (count >= 100) break
                    val rawObj = memories.optJSONObject(i)
                    val memText = (rawObj?.optString("text") ?: memories.optString(i)).trim().take(2000)
                    val memCategory = rawObj?.optString("category")?.trim()?.lowercase()?.take(40)?.ifBlank { "geral" } ?: "geral"
                    if (memText.isBlank()) continue
                    val row = ContentValues().apply {
                        put("text", memText)
                        put("saved_at", System.currentTimeMillis())
                        put("category", memCategory)
                    }
                    if (db.insertWithOnConflict("memories", null, row, SQLiteDatabase.CONFLICT_IGNORE) != -1L) count++
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            lastSavedCache.clear()
            return added
        }
    }
}
