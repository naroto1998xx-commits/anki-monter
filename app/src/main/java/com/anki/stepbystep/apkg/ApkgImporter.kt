package com.anki.stepbystep.apkg

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.anki.stepbystep.data.db.AppDatabase
import com.anki.stepbystep.data.db.CardEntity
import com.anki.stepbystep.data.db.CardState
import com.anki.stepbystep.data.db.DeckEntity
import com.github.luben.zstd.ZstdInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Imports an Anki `.apkg` package — and only that format, as required.
 *
 * A `.apkg` is a zip holding a SQLite collection plus numbered media files. Three layouts
 * exist and all three are handled:
 *  * legacy — `collection.anki2` with a JSON `media` manifest;
 *  * 2021 — `collection.anki21` (the `.anki2` beside it is only an "upgrade me" stub);
 *  * v3 — `collection.anki21b`, with the manifest and media compressed using Zstandard.
 */
class ApkgImporter(private val context: Context) {

    sealed interface Result {
        data class Success(
            val deckId: Long,
            val deckName: String,
            val imported: Int,
            val skipped: Int,
            val mediaFiles: Int
        ) : Result

        data class Failure(val reason: Reason, val detail: String = "") : Result
    }

    enum class Reason { NOT_A_ZIP, NO_COLLECTION, UNREADABLE_COLLECTION, EMPTY, IO }

    suspend fun import(uri: Uri, onProgress: (Int) -> Unit = {}): Result = withContext(Dispatchers.IO) {
        val fileName = displayName(uri)
        if (!fileName.endsWith(".apkg", ignoreCase = true)) {
            // The picker filters by extension, but a "share to" intent can hand us anything.
            val looksLikeZip = runCatching {
                context.contentResolver.openInputStream(uri)?.use { readMagic(it) } == ZIP_MAGIC
            }.getOrDefault(false)
            if (!looksLikeZip) return@withContext Result.Failure(Reason.NOT_A_ZIP, fileName)
        }

        val staging = File(context.cacheDir, "import-${System.currentTimeMillis()}.apkg")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                staging.outputStream().use { input.copyTo(it) }
            } ?: return@withContext Result.Failure(Reason.IO, fileName)

            ZipFile(staging).use { zip ->
                val collectionEntry = COLLECTION_NAMES.firstNotNullOfOrNull { zip.getEntry(it) }
                    ?: return@withContext Result.Failure(Reason.NO_COLLECTION, fileName)

                val deckName = fileName.substringBeforeLast(".").ifBlank { "Anki deck" }
                val deckDir = File(context.filesDir, "decks/${System.currentTimeMillis()}").apply { mkdirs() }
                val mediaDir = File(deckDir, "media").apply { mkdirs() }
                val collectionFile = File(deckDir, "collection.sqlite")

                zip.getInputStream(collectionEntry).use { raw ->
                    maybeDecompress(raw).use { input ->
                        collectionFile.outputStream().use { input.copyTo(it) }
                    }
                }
                onProgress(10)

                val mediaCount = extractMedia(zip, mediaDir)
                onProgress(25)

                val db = AppDatabase.get(context)
                val deckId = db.deckDao().insert(
                    DeckEntity(
                        name = deckName,
                        sourceFileName = fileName,
                        importedAt = System.currentTimeMillis(),
                        cardCount = 0,
                        mediaDir = mediaDir.absolutePath
                    )
                )

                val stats = try {
                    AnkiDbReader(collectionFile).use { reader ->
                        val total = reader.countCards().coerceAtLeast(1L)
                        // Uri.fromFile percent-encodes spaces and non-ASCII deck names so WebView
                        // can resolve images/audio reliably from the app-private media folder.
                        val mediaBaseUrl = Uri.fromFile(mediaDir).toString()
                        val batch = ArrayList<CardEntity>(BATCH_SIZE)
                        var seen = 0

                        val result = reader.forEachCard { parsed ->
                            batch += toEntity(parsed, deckId, mediaBaseUrl, reader.createdSeconds)
                            seen++
                            if (batch.size >= BATCH_SIZE) {
                                db.cardDao().insertAllNow(batch)
                                batch.clear()
                                onProgress(25 + (70L * seen / total).toInt().coerceAtMost(70))
                            }
                        }
                        if (batch.isNotEmpty()) db.cardDao().insertAllNow(batch)
                        result
                    }
                } catch (e: Exception) {
                    db.deckDao().delete(deckId)
                    deckDir.deleteRecursively()
                    return@withContext Result.Failure(Reason.UNREADABLE_COLLECTION, e.message.orEmpty())
                }

                // The SQLite copy has served its purpose: the rendered cards live in Room now.
                collectionFile.delete()

                if (stats.imported == 0) {
                    db.deckDao().delete(deckId)
                    deckDir.deleteRecursively()
                    return@withContext Result.Failure(Reason.EMPTY, fileName)
                }

                db.deckDao().setCardCount(deckId, stats.imported)
                onProgress(100)
                Result.Success(deckId, deckName, stats.imported, stats.skipped, mediaCount)
            }
        } catch (e: java.util.zip.ZipException) {
            Result.Failure(Reason.NOT_A_ZIP, e.message.orEmpty())
        } catch (e: Exception) {
            Result.Failure(Reason.IO, e.message.orEmpty())
        } finally {
            staging.delete()
        }
    }

    private fun toEntity(
        parsed: AnkiDbReader.ParsedCard,
        deckId: Long,
        mediaBaseUrl: String,
        createdSeconds: Long
    ): CardEntity {
        val now = System.currentTimeMillis()
        // Anki's own progress is carried over, so an imported deck does not restart from zero.
        val state = when {
            parsed.ankiQueue < 0 -> CardState.SUSPENDED
            parsed.ankiType == 0 -> CardState.NEW
            parsed.ankiType == 2 -> CardState.REVIEW
            else -> CardState.LEARNING
        }
        val dueAt = when (state) {
            CardState.NEW, CardState.SUSPENDED -> 0L
            // Review cards store `due` as a day offset from the collection's creation date.
            CardState.REVIEW -> ((createdSeconds + parsed.ankiDue * SECONDS_PER_DAY) * 1000L)
                .coerceAtLeast(0L)
            else -> now
        }
        return CardEntity(
            deckId = deckId,
            ankiCardId = parsed.ankiCardId,
            ankiNoteId = parsed.ankiNoteId,
            subDeck = parsed.deckName,
            ordinal = parsed.ordinal,
            questionHtml = TemplateRenderer.rewriteMedia(parsed.questionHtml, mediaBaseUrl),
            answerHtml = TemplateRenderer.rewriteMedia(parsed.answerHtml, mediaBaseUrl),
            css = TemplateRenderer.rewriteMedia(parsed.css, mediaBaseUrl),
            tags = parsed.tags,
            preview = parsed.preview,
            state = state,
            dueAt = dueAt,
            intervalDays = parsed.intervalDays.coerceAtLeast(0),
            easeFactor = if (parsed.easeFactor <= 0) 2500 else parsed.easeFactor,
            reps = parsed.reps,
            lapses = parsed.lapses,
            isLeech = parsed.lapses >= LEECH_THRESHOLD
        )
    }

    // ---------------------------------------------------------------- media

    /**
     * Media is stored as files named "0", "1", … plus a `media` manifest mapping those indices
     * to real names. The manifest is JSON in old packages and Zstandard-compressed protobuf in
     * v3 ones; in v3 the media files themselves are compressed too.
     */
    private fun extractMedia(zip: ZipFile, mediaDir: File): Int {
        val entry = zip.getEntry("media") ?: return 0
        val manifest = zip.getInputStream(entry).use { maybeDecompress(it).readBytes() }
        val names = parseMediaManifest(manifest)
        if (names.isEmpty()) return 0

        var written = 0
        for ((index, name) in names) {
            val safeName = sanitize(name) ?: continue
            val fileEntry: ZipEntry = zip.getEntry(index.toString()) ?: continue
            runCatching {
                zip.getInputStream(fileEntry).use { raw ->
                    maybeDecompress(raw).use { input ->
                        File(mediaDir, safeName).outputStream().use { input.copyTo(it) }
                    }
                }
                written++
            }
        }
        return written
    }

    private fun parseMediaManifest(bytes: ByteArray): Map<Int, String> {
        val out = LinkedHashMap<Int, String>()
        val asText = bytes.toString(Charsets.UTF_8)
        if (asText.trimStart().startsWith("{")) {
            runCatching {
                val json = JSONObject(asText)
                for (key in json.keys()) {
                    val index = key.toIntOrNull() ?: continue
                    out[index] = json.optString(key)
                }
            }
            if (out.isNotEmpty()) return out
        }
        // v3: MediaEntries { repeated MediaEntry entries = 1 }, MediaEntry { string name = 1 }.
        MiniProto.repeated(bytes, 1).forEachIndexed { index, entryBytes ->
            MiniProto.string(entryBytes, 1)?.let { out[index] = it }
        }
        return out
    }

    /** Media names come from an untrusted archive, so strip any path component. */
    private fun sanitize(name: String): String? {
        val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
        if (base.isEmpty() || base == "." || base == "..") return null
        return base.take(180)
    }

    // ---------------------------------------------------------------- io helpers

    /** Wraps [input] in a Zstandard decoder when the stream carries the zstd magic number. */
    private fun maybeDecompress(input: InputStream): InputStream {
        val buffered = input.buffered(BUFFER)
        buffered.mark(4)
        val magic = readMagic(buffered)
        buffered.reset()
        return if (magic == ZSTD_MAGIC) ZstdInputStream(buffered) else buffered
    }

    /** Reads the first four bytes as a little-endian int, or 0 if the stream is shorter. */
    private fun readMagic(input: InputStream): Int {
        val header = ByteArray(4)
        var read = 0
        while (read < 4) {
            val n = input.read(header, read, 4 - read)
            if (n <= 0) break
            read += n
        }
        if (read < 4) return 0
        return (header[0].toInt() and 0xFF) or
            ((header[1].toInt() and 0xFF) shl 8) or
            ((header[2].toInt() and 0xFF) shl 16) or
            ((header[3].toInt() and 0xFF) shl 24)
    }

    private fun displayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cur ->
                val index = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cur.moveToFirst() && !cur.isNull(index)) {
                    return cur.getString(index).orEmpty()
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/').orEmpty()
    }

    companion object {
        private val COLLECTION_NAMES = listOf(
            "collection.anki21b", "collection.anki21", "collection.anki2"
        )
        private const val BATCH_SIZE = 400
        private const val BUFFER = 32 * 1024
        private const val LEECH_THRESHOLD = 8
        private const val SECONDS_PER_DAY = 86_400L

        /** Zip local file header signature, little-endian. */
        private const val ZIP_MAGIC = 0x04034B50
        /** Zstandard frame magic, little-endian. */
        private val ZSTD_MAGIC = 0xFD2FB528.toInt()
    }
}
