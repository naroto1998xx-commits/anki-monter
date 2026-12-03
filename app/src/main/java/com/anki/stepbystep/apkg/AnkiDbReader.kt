package com.anki.stepbystep.apkg

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import java.io.File

/**
 * Reads an Anki collection database that was extracted from a `.apkg`.
 *
 * Two on-disk schemas are in the wild and both are supported:
 *  * schema 11 — note types and decks live as JSON blobs in the single-row `col` table;
 *  * schema 18+ — they live in real `notetypes` / `fields` / `templates` / `decks` tables,
 *    with the interesting strings inside protobuf `config` blobs (see [MiniProto]).
 */
class AnkiDbReader(dbFile: File) : AutoCloseable {

    private val db: SQLiteDatabase = SQLiteDatabase.openDatabase(
        dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY
    )

    private val hasNotetypeTables: Boolean = tableExists("notetypes") && tableExists("templates")

    /** Collection creation time, in seconds. Review cards store their due date as an offset. */
    val createdSeconds: Long = querySingleLong("SELECT crt FROM col LIMIT 1") ?: 0L

    class NoteType(
        val id: Long,
        val name: String,
        val isCloze: Boolean,
        val css: String,
        val fieldNames: List<String>,
        /** ordinal -> (question format, answer format) */
        val templates: Map<Int, Pair<String, String>>
    )

    class ParsedCard(
        val ankiCardId: Long,
        val ankiNoteId: Long,
        val deckName: String,
        val ordinal: Int,
        val questionHtml: String,
        val answerHtml: String,
        val css: String,
        val tags: String,
        val preview: String,
        val intervalDays: Int,
        val easeFactor: Int,
        val reps: Int,
        val lapses: Int,
        val ankiType: Int,
        val ankiQueue: Int,
        /** Raw `cards.due`: a day offset for review cards, a queue position for new ones. */
        val ankiDue: Long
    )

    class ImportStats(val imported: Int, val skipped: Int)

    fun countCards(): Long = querySingleLong("SELECT count(*) FROM cards") ?: 0L

    /**
     * Walks every card, renders both sides and hands them to [consume]. Cards whose note type
     * or template is missing are skipped instead of aborting the import — one broken row in a
     * 10k-card deck should not cost the user the other 9,999.
     */
    fun forEachCard(consume: (ParsedCard) -> Unit): ImportStats {
        val noteTypes = readNoteTypes()
        val deckNames = readDeckNames()
        var imported = 0
        var skipped = 0

        val sql = """
            SELECT c.id, c.nid, c.did, c.odid, c.ord, c.type, c.queue, c.ivl, c.factor,
                   c.reps, c.lapses, n.mid, n.flds, n.tags, n.sfld, c.due
            FROM cards c JOIN notes n ON n.id = c.nid
            ORDER BY c.due, c.id
        """.trimIndent()

        db.rawQuery(sql, null).use { cur ->
            while (cur.moveToNext()) {
                val parsed = runCatching { parseRow(cur, noteTypes, deckNames) }.getOrNull()
                if (parsed == null) {
                    skipped++
                } else {
                    consume(parsed)
                    imported++
                }
            }
        }
        return ImportStats(imported, skipped)
    }

    private fun parseRow(
        cur: Cursor,
        noteTypes: Map<Long, NoteType>,
        deckNames: Map<Long, String>
    ): ParsedCard? {
        val noteType = noteTypes[cur.getLong(11)] ?: return null
        val ordinal = cur.getInt(4)
        // Cloze note types have a single template that every deletion reuses.
        val template = noteType.templates[if (noteType.isCloze) 0 else ordinal]
            ?: noteType.templates[0]
            ?: return null

        val fieldValues = cur.str(12).split(FIELD_SEPARATOR)
        val fields = LinkedHashMap<String, String>()
        noteType.fieldNames.forEachIndexed { i, name ->
            fields[name] = fieldValues.getOrElse(i) { "" }
        }

        // A card sitting in a filtered deck keeps its home deck in `odid`.
        val originalDeck = cur.getLong(3)
        val deckId = if (originalDeck != 0L) originalDeck else cur.getLong(2)
        val deckName = deckNames[deckId] ?: "Default"
        val tags = cur.str(13).trim()

        val question = TemplateRenderer.render(
            format = template.first,
            fields = fields,
            ordinal = ordinal,
            deckName = deckName,
            tags = tags,
            isQuestion = true
        )
        val answer = TemplateRenderer.render(
            format = template.second,
            fields = fields,
            ordinal = ordinal,
            deckName = deckName,
            tags = tags,
            frontSide = question,
            isQuestion = false
        )

        val preview = TemplateRenderer.stripHtml(
            cur.str(14).ifBlank { TemplateRenderer.stripHtml(question) }
        ).take(160)

        return ParsedCard(
            ankiCardId = cur.getLong(0),
            ankiNoteId = cur.getLong(1),
            deckName = deckName,
            ordinal = ordinal,
            questionHtml = question,
            answerHtml = answer,
            css = noteType.css,
            tags = tags,
            preview = preview,
            intervalDays = cur.getInt(7),
            easeFactor = cur.getInt(8),
            reps = cur.getInt(9),
            lapses = cur.getInt(10),
            ankiType = cur.getInt(5),
            ankiQueue = cur.getInt(6),
            ankiDue = cur.getLong(15)
        )
    }

    // ---------------------------------------------------------------- note types

    private fun readNoteTypes(): Map<Long, NoteType> =
        if (hasNotetypeTables) readNoteTypesFromTables() else readNoteTypesFromJson()

    /** Schema 11: one JSON blob in `col.models`. */
    private fun readNoteTypesFromJson(): Map<Long, NoteType> {
        val json = querySingleString("SELECT models FROM col LIMIT 1") ?: return emptyMap()
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyMap()
        val out = HashMap<Long, NoteType>()
        for (key in root.keys()) {
            val model = root.optJSONObject(key) ?: continue
            val id = key.toLongOrNull() ?: model.optLong("id")

            val fieldNames = ArrayList<String>()
            model.optJSONArray("flds")?.let { arr ->
                for (i in 0 until arr.length()) {
                    fieldNames += arr.optJSONObject(i)?.optString("name").orEmpty()
                }
            }

            val templates = HashMap<Int, Pair<String, String>>()
            model.optJSONArray("tmpls")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i) ?: continue
                    val ord = if (t.has("ord")) t.optInt("ord") else i
                    templates[ord] = t.optString("qfmt") to t.optString("afmt")
                }
            }

            out[id] = NoteType(
                id = id,
                name = model.optString("name"),
                isCloze = model.optInt("type") == 1,
                css = model.optString("css"),
                fieldNames = fieldNames,
                templates = templates
            )
        }
        return out
    }

    /** Schema 18+: real tables, with the formats hidden inside protobuf `config` blobs. */
    private fun readNoteTypesFromTables(): Map<Long, NoteType> {
        val fieldsByType = HashMap<Long, MutableList<Pair<Int, String>>>()
        db.rawQuery("SELECT ntid, ord, name FROM fields ORDER BY ntid, ord", null).use { cur ->
            while (cur.moveToNext()) {
                fieldsByType.getOrPut(cur.getLong(0)) { ArrayList() } += cur.getInt(1) to cur.str(2)
            }
        }

        val templatesByType = HashMap<Long, MutableMap<Int, Pair<String, String>>>()
        db.rawQuery("SELECT ntid, ord, config FROM templates ORDER BY ntid, ord", null).use { cur ->
            while (cur.moveToNext()) {
                val blob = cur.getBlob(2) ?: continue
                val formats = templateFormats(blob) ?: continue
                templatesByType.getOrPut(cur.getLong(0)) { HashMap() }[cur.getInt(1)] = formats
            }
        }

        val out = HashMap<Long, NoteType>()
        db.rawQuery("SELECT id, name, config FROM notetypes", null).use { cur ->
            while (cur.moveToNext()) {
                val id = cur.getLong(0)
                val config = cur.getBlob(2)
                val kind = config?.let { blob ->
                    MiniProto.fields(blob)
                        .firstOrNull { it.number == 1 && it.wireType == MiniProto.WIRE_VARINT }
                        ?.varint
                } ?: 0L
                out[id] = NoteType(
                    id = id,
                    name = cur.str(1),
                    isCloze = kind == 1L,
                    css = config?.let { cssFromConfig(it) }.orEmpty(),
                    fieldNames = fieldsByType[id]?.sortedBy { it.first }?.map { it.second }
                        ?: emptyList(),
                    templates = templatesByType[id] ?: emptyMap()
                )
            }
        }
        return out
    }

    /**
     * `Notetype.Template.Config` keeps `q_format` in field 1 and `a_format` in field 2. If a
     * future layout moves them, fall back to "the first two strings that look like a
     * template", so this build keeps working against newer exports.
     */
    private fun templateFormats(blob: ByteArray): Pair<String, String>? {
        val q = MiniProto.string(blob, 1)
        val a = MiniProto.string(blob, 2)
        if (q != null && (q.contains("{{") || a?.contains("{{") == true)) return q to a.orEmpty()

        val texts = MiniProto.fields(blob)
            .filter { it.wireType == MiniProto.WIRE_LENGTH }
            .mapNotNull { it.bytes?.toString(Charsets.UTF_8) }
            .filter { it.contains("{{") }
        if (texts.isEmpty()) return null
        return texts[0] to texts.getOrElse(1) { "" }
    }

    private fun cssFromConfig(blob: ByteArray): String {
        MiniProto.string(blob, 3)?.let { if (looksLikeCss(it)) return it }
        return MiniProto.fields(blob)
            .filter { it.wireType == MiniProto.WIRE_LENGTH }
            .mapNotNull { it.bytes?.toString(Charsets.UTF_8) }
            .firstOrNull { looksLikeCss(it) }
            .orEmpty()
    }

    private fun looksLikeCss(text: String): Boolean =
        text.contains("{") && text.contains("}") && !text.contains("{{")

    // ---------------------------------------------------------------- decks

    private fun readDeckNames(): Map<Long, String> {
        val out = HashMap<Long, String>()
        if (tableExists("decks") && columnExists("decks", "name")) {
            runCatching {
                db.rawQuery("SELECT id, name FROM decks", null).use { cur ->
                    while (cur.moveToNext()) {
                        out[cur.getLong(0)] = cur.str(1).replace(DECK_SEPARATOR, "::")
                    }
                }
            }
        }
        if (out.isEmpty()) {
            querySingleString("SELECT decks FROM col LIMIT 1")?.let { json ->
                runCatching {
                    val root = JSONObject(json)
                    for (key in root.keys()) {
                        val deck = root.optJSONObject(key) ?: continue
                        out[key.toLongOrNull() ?: deck.optLong("id")] = deck.optString("name")
                    }
                }
            }
        }
        return out
    }

    // ---------------------------------------------------------------- helpers

    private fun tableExists(name: String): Boolean =
        (querySingleLong(
            "SELECT count(*) FROM sqlite_master WHERE type='table' AND name=?", arrayOf(name)
        ) ?: 0L) > 0L

    private fun columnExists(table: String, column: String): Boolean = runCatching {
        db.rawQuery("PRAGMA table_info($table)", null).use { cur ->
            while (cur.moveToNext()) {
                if (cur.str(1).equals(column, ignoreCase = true)) return true
            }
        }
        false
    }.getOrDefault(false)

    private fun querySingleLong(sql: String, args: Array<String>? = null): Long? = runCatching {
        db.rawQuery(sql, args).use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
    }.getOrNull()

    private fun querySingleString(sql: String): String? = runCatching {
        db.rawQuery(sql, null).use { if (it.moveToFirst() && !it.isNull(0)) it.getString(0) else null }
    }.getOrNull()

    private fun Cursor.str(index: Int): String =
        if (isNull(index)) "" else getString(index).orEmpty()

    override fun close() {
        runCatching { db.close() }
    }

    companion object {
        /** Anki packs a note's fields into one column, separated by the unit separator. */
        const val FIELD_SEPARATOR = "\u001f"

        /** Schema 18 nests deck names with 0x1f; schema 11 used a literal "::". */
        const val DECK_SEPARATOR = "\u001f"
    }
}
