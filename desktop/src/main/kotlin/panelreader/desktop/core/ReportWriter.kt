package panelreader.desktop.core

import java.io.File
import java.io.IOException
import java.nio.file.Files
import org.json.JSONArray
import org.json.JSONObject

object ReportWriter {

    fun writeCsv(file: File, items: List<ExecutedItem>, missingIssues: Map<String, List<Int>>): File {
        file.parentFile?.mkdirs()
        val sb = StringBuilder("\uFEFF")
        sb.append("status;source;destination;series;issue;arc;arcRange;year;confidence;detectedSource;note;error\r\n")
        items.forEach { item ->
            val plan = item.plan
            val org = plan.organization
            val range = if (org.arcIssueRangeStart > 0 && org.arcIssueRangeEnd >= org.arcIssueRangeStart) {
                if (org.arcIssueRangeStart == org.arcIssueRangeEnd) "#${org.arcIssueRangeStart}"
                else "#${org.arcIssueRangeStart}–#${org.arcIssueRangeEnd}"
            } else ""
            val issue = if (org.issueNumber > 0.0) OrganizationText.formatIssueLabel(org.issueNumber) else ""
            val noteText = (plan.notes + listOfNotNull(org.note.takeIf { it.isNotBlank() })).joinToString(" | ")
            val row = listOf(
                item.status.label,
                plan.file.absolutePath,
                item.finalDestination.absolutePath,
                org.seriesName,
                issue,
                org.storyArc,
                range,
                if (org.chronologyYear > 0) org.chronologyYear.toString() else "",
                org.status.label,
                org.source,
                noteText,
                item.message.ifBlank { plan.error.orEmpty() },
            )
            sb.append(row.joinToString(";") { csvEscape(it) }).append("\r\n")
        }
        if (missingIssues.isNotEmpty()) {
            sb.append("\r\n").append("Неполные истории (не хватает выпусков):\r\n")
            missingIssues.forEach { (arc, missing) ->
                sb.append(csvEscape(arc)).append(";").append(csvEscape(missing.joinToString(", ") { "#$it" })).append("\r\n")
            }
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun writeJson(file: File, items: List<ExecutedItem>, missingIssues: Map<String, List<Int>>): File {
        file.parentFile?.mkdirs()
        val itemsArray = JSONArray()
        items.forEach { item ->
            val plan = item.plan
            val org = plan.organization
            itemsArray.put(JSONObject().apply {
                put("status", item.status.name)
                put("statusLabel", item.status.label)
                put("source", plan.file.absolutePath)
                put("destination", item.finalDestination.absolutePath)
                put("series", org.seriesName)
                put("issue", org.issueNumber)
                put("storyArc", org.storyArc)
                put("arcIssueRangeStart", org.arcIssueRangeStart)
                put("arcIssueRangeEnd", org.arcIssueRangeEnd)
                put("chronologyYear", org.chronologyYear)
                put("confidence", org.status.name)
                put("confidenceLabel", org.status.label)
                put("detectedSource", org.source)
                put("note", org.note)
                put("folderPath", plan.comic.folderPath)
                put("plannedAction", plan.action.name)
                put("message", item.message)
                put("error", plan.error.orEmpty())
            })
        }
        val missingArray = JSONArray()
        missingIssues.forEach { (arc, missing) ->
            missingArray.put(JSONObject().apply {
                put("arc", arc)
                put("missing", JSONArray(missing))
            })
        }
        val root = JSONObject().apply {
            put("generator", "PanelReader Organizer")
            put("generatedAt", System.currentTimeMillis())
            put("items", itemsArray)
            put("missingIssues", missingArray)
        }
        file.writeText(root.toString(2), Charsets.UTF_8)
        return file
    }

    fun writeUndoManifest(file: File, sourceDir: File, targetDir: File, entries: List<Pair<File, File>>): File {
        file.parentFile?.mkdirs()
        val entryArray = JSONArray()
        entries.forEach { (from, to) ->
            entryArray.put(JSONObject().apply {
                put("from", from.absolutePath)
                put("to", to.absolutePath)
            })
        }
        val root = JSONObject().apply {
            put("schema", 1)
            put("createdAt", System.currentTimeMillis())
            put("sourceDir", sourceDir.absolutePath)
            put("targetDir", targetDir.absolutePath)
            put("entries", entryArray)
        }
        file.writeText(root.toString(2), Charsets.UTF_8)
        return file
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        return if (clean.contains(';') || clean.contains('"')) {
            "\"" + clean.replace("\"", "\"\"") + "\""
        } else {
            clean
        }
    }
}

data class UndoResult(
    val restored: Int,
    val skipped: Int,
    val errors: Int,
    val messages: List<String>,
)

/** Reverts moves recorded in an undo manifest produced by [ComicOrganizer.apply]. */
object UndoManager {
    fun undo(manifestFile: File): UndoResult {
        val root = JSONObject(manifestFile.readText(Charsets.UTF_8))
        val entries = root.optJSONArray("entries") ?: JSONArray()
        val pairs = ArrayList<Pair<File, File>>()
        for (i in 0 until entries.length()) {
            val obj = entries.optJSONObject(i) ?: continue
            val from = obj.optString("from", "").takeIf { it.isNotBlank() } ?: continue
            val to = obj.optString("to", "").takeIf { it.isNotBlank() } ?: continue
            pairs.add(File(from) to File(to))
        }
        var restored = 0
        var skipped = 0
        var errors = 0
        val messages = ArrayList<String>()
        pairs.asReversed().forEach { (from, to) ->
            if (!to.exists()) {
                skipped++
                messages.add("Нет файла для возврата: ${to.absolutePath}")
                return@forEach
            }
            if (from.exists()) {
                skipped++
                messages.add("Исходное место уже занято: ${from.absolutePath}")
                return@forEach
            }
            try {
                from.parentFile?.mkdirs()
                try {
                    Files.move(to.toPath(), from.toPath())
                } catch (_: IOException) {
                    Files.copy(to.toPath(), from.toPath())
                    if (from.length() != to.length()) {
                        from.delete()
                        throw IOException("Размер скопированного файла не совпадает")
                    }
                    if (!to.delete()) {
                        from.delete()
                        throw IOException("Не удалось удалить файл из новой папки")
                    }
                }
                restored++
            } catch (t: Throwable) {
                errors++
                messages.add("${from.name}: ${t.message ?: "ошибка"}")
            }
        }
        if (restored > 0 && skipped == 0 && errors == 0) {
            // Mark the manifest as consumed so the same batch is not undone twice by accident.
            runCatching {
                val done = File(manifestFile.parentFile, manifestFile.name.removeSuffix(".json") + ".done")
                manifestFile.renameTo(done)
            }
        }
        return UndoResult(restored, skipped, errors, messages)
    }
}
