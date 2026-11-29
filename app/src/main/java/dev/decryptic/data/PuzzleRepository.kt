package dev.decryptic.data

import dev.decryptic.model.Puzzle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/** Saved puzzles: one JSON file per puzzle, plus the picture it was read from, in the app's private folder. */
class PuzzleRepository(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    init {
        dir.mkdirs()
    }

    fun imageFile(name: String) = File(dir, name)

    suspend fun list(): List<Puzzle> = withContext(Dispatchers.IO) {
        dir.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { f -> runCatching { json.decodeFromString<Puzzle>(f.readText()) }.getOrNull() }
            .sortedByDescending { it.updatedAt }
    }

    suspend fun load(id: String): Puzzle? = withContext(Dispatchers.IO) {
        val f = File(dir, "$id.json")
        if (!f.exists()) null else runCatching { json.decodeFromString<Puzzle>(f.readText()) }.getOrNull()
    }

    suspend fun save(puzzle: Puzzle) = withContext(Dispatchers.IO) {
        val target = File(dir, "${puzzle.id}.json")
        val tmp = File(dir, "${puzzle.id}.json.tmp")
        tmp.writeText(json.encodeToString(Puzzle.serializer(), puzzle))
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }

    suspend fun delete(puzzle: Puzzle) = withContext(Dispatchers.IO) {
        File(dir, "${puzzle.id}.json").delete()
        puzzle.imageFile?.let { File(dir, it).delete() }
        puzzle.titleImageFile?.let { File(dir, it).delete() }
    }
}
