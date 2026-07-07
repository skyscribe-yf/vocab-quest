package com.vocablearn.data.csv

import com.vocablearn.data.local.WordEntity
import java.io.BufferedReader

/**
 * Parse a CSV word list into [WordEntity] rows. Accepts a header row; required columns are
 * `word` and `definition`. Optional: phonetic, pos, example, exampleTranslation, tags, difficulty.
 *
 * Tolerant: missing optional columns default; unknown columns are ignored; rows with an empty
 * word or definition are skipped. Quoted fields with embedded commas are supported.
 */
object CsvImporter {

    private val REQUIRED = listOf("word", "definition")
    private val OPTIONAL = listOf("phonetic", "pos", "example", "exampleTranslation", "tags", "difficulty")

    data class Result(val words: List<WordEntity>, val imported: Int, val skipped: Int, val errors: List<String>)

    fun parse(reader: BufferedReader, deckId: Long = 0L, source: String = "csv"): Result {
        val words = mutableListOf<WordEntity>()
        val errors = mutableListOf<String>()
        var skipped = 0

        val header = parseLine(reader.readLine())
        if (header.isEmpty()) return Result(emptyList(), 0, 0, listOf("Empty file"))

        val idx = mapColumnIndices(header)
        val lowerNames = idx.values.map { it.lowercase() }.toSet()
        REQUIRED.forEach { col -> if (col.lowercase() !in lowerNames) errors.add("Missing required column: $col") }
        if (errors.isNotEmpty()) return Result(emptyList(), 0, 0, errors)

        val wordCol = idx.keys.first { idx[it]!!.lowercase() == "word" }
        val defCol = idx.keys.first { idx[it]!!.lowercase() == "definition" }
        fun col(name: String): Int? = idx.entries.firstOrNull { it.value.lowercase() == name }?.key

        var lineNo = 1
        var raw = reader.readLine()
        while (raw != null) {
            lineNo++
            val fields = parseLine(raw)
            if (fields.all { it.isBlank() }) { raw = reader.readLine(); continue }
            val word = fields.getOrNull(wordCol)?.trim().orEmpty()
            val definition = fields.getOrNull(defCol)?.trim().orEmpty()
            if (word.isEmpty() || definition.isEmpty()) { skipped++; raw = reader.readLine(); continue }
            val difficulty = col("difficulty")?.let { fields.getOrNull(it)?.trim()?.toIntOrNull() } ?: 3
            words.add(
                WordEntity(
                    text = word,
                    phonetic = col("phonetic")?.let { fields.getOrNull(it)?.trim() } ?: "",
                    partOfSpeech = col("pos")?.let { fields.getOrNull(it)?.trim() } ?: "",
                    definition = definition,
                    example = col("example")?.let { fields.getOrNull(it)?.trim() } ?: "",
                    exampleTranslation = col("exampleTranslation")?.let { fields.getOrNull(it)?.trim() } ?: "",
                    tags = col("tags")?.let { fields.getOrNull(it)?.trim() } ?: "",
                    difficulty = difficulty.coerceIn(1, 5),
                    deckId = deckId,
                    source = source,
                )
            )
            raw = reader.readLine()
        }
        return Result(words, words.size, skipped, errors)
    }

    private fun mapColumnIndices(header: List<String>): Map<Int, String> {
        // ponytail: explicit mutableMapOf loop avoids a toMap() inference hiccup on some Kotlins.
        val map = mutableMapOf<Int, String>()
        header.forEachIndexed { i, name -> if (name.trim().isNotEmpty()) map[i] = name.trim() }
        return map
    }

    /** Minimal RFC-4180-ish line parser: supports quoted fields and doubled quotes. */
    private fun parseLine(line: String?): List<String> {
        if (line.isNullOrEmpty()) return emptyList()
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                inQuotes && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i += 2; continue }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> { out.add(sb.toString()); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        out.add(sb.toString())
        return out
    }
}