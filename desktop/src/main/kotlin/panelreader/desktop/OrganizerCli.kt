package panelreader.desktop

import panelreader.desktop.core.ComicOrganizer
import panelreader.desktop.core.MetadataStatus
import panelreader.desktop.core.NetworkDiagnostics
import panelreader.desktop.core.OrganizerOptions
import panelreader.desktop.core.OrganizerPlanResult
import panelreader.desktop.core.PlannedAction
import panelreader.desktop.core.RenameMode
import panelreader.desktop.core.ReportWriter
import panelreader.desktop.core.RunSummary
import panelreader.desktop.core.SortMode
import panelreader.desktop.core.UndoManager
import java.io.File
import java.io.PrintStream

object OrganizerCli {
    const val VERSION = "1.0.1"

    fun run(args: Array<String>, out: PrintStream = System.out, err: PrintStream = System.err): Int {
        if (args.isEmpty()) {
            printHelp(out)
            return 0
        }
        var command = "plan"
        var startIndex = 0
        val first = args[0]
        if (!first.startsWith("-")) {
            when (first.lowercase()) {
                "plan", "apply", "undo", "check", "help", "version" -> {
                    command = first.lowercase()
                    startIndex = 1
                }
                else -> {
                    err.println("Неизвестная команда: $first")
                    err.println("Подсказка: panel-organizer --help")
                    return 2
                }
            }
        }
        val rest = args.drop(startIndex)

        if (command == "help") {
            printHelp(out)
            return 0
        }
        if (command == "version") {
            out.println("PanelReader Organizer $VERSION")
            return 0
        }
        if (command == "check") {
            out.println("Проверка сети (прокси Java: ${NetworkDiagnostics.proxySummary()}):")
            val checks = NetworkDiagnostics.checkAll()
            checks.forEach { check ->
                out.println("[${if (check.ok) "OK" else "ОШИБКА"}] ${check.name} — ${check.message}")
            }
            val failed = checks.filterNot { it.ok }
            if (failed.isNotEmpty()) {
                out.println()
                out.println("Интернет может работать, а отдельные сервисы — быть недоступны (блокировка, VPN/прокси, антивирус с проверкой HTTPS, системное время).")
                out.println("Java учитывает системный прокси Windows при запуске через panel-organizer-cli.bat / PanelReader Organizer.exe; для полностью офлайн-режима используйте --offline.")
            }
            return if (failed.isEmpty()) 0 else 3
        }
        if (rest.any { it == "--help" || it == "-h" }) {
            printHelp(out)
            return 0
        }
        if (command == "undo") {
            val manifest = rest.firstOrNull { !it.startsWith("-") }
            if (manifest == null) {
                err.println("Укажите файл манифеста: panel-organizer undo <undo-....json>")
                return 2
            }
            val file = File(manifest)
            if (!file.isFile) {
                err.println("Манифест не найден: ${file.absolutePath}")
                return 1
            }
            return runCatching {
                val result = UndoManager.undo(file)
                out.println("Отмена перемещения: восстановлено ${result.restored}, пропущено ${result.skipped}, ошибок ${result.errors}")
                result.messages.forEach { out.println("  $it") }
                if (result.errors > 0) 3 else 0
            }.getOrElse {
                err.println("Ошибка отмены: ${it.message ?: "неизвестная ошибка"}")
                1
            }
        }

        val parsed = parseOptions(rest)
        if (parsed.error != null) {
            err.println(parsed.error)
            return 2
        }
        if (parsed.help) {
            printHelp(out)
            return 0
        }
        val source = parsed.source?.let(::File)
        if (source == null) {
            err.println("Не указана исходная папка: --source <папка>")
            return 2
        }
        if (!source.isDirectory) {
            err.println("Исходная папка не найдена: ${source.absolutePath}")
            return 1
        }
        val target = parsed.target?.let(::File) ?: source
        if (target.exists() && !target.isDirectory) {
            err.println("Целевой путь не является папкой: ${target.absolutePath}")
            return 1
        }
        val options = OrganizerOptions(
            sourceDir = source,
            targetDir = target,
            onlineLookup = !parsed.offline,
            sortMode = parsed.sortMode,
            renameMode = parsed.renameMode,
            copyInsteadOfMove = parsed.copy,
            removeEmptyDirs = !parsed.keepEmptyDirs,
        )
        return runCatching {
            val organizer = ComicOrganizer(options)
            out.println("Исходная папка: ${source.absolutePath}")
            out.println("Целевая папка: ${target.absolutePath}")
            out.println(
                "Режим: ${if (options.copyInsteadOfMove) "копирование" else "перемещение"} • " +
                    "структура: ${options.sortMode.label} • имена: ${options.renameMode.label} • " +
                    "онлайн-поиск: ${if (options.onlineLookup) "Википедия (EN/RU) + OpenLibrary" else "выключен"}"
            )
            val progress = { done: Int, total: Int, label: String ->
                if (total > 0 && (done == 0 || done == total || done % 25 == 0)) {
                    out.println("  [$done/$total] $label")
                }
            }
            val plan = organizer.plan(progress = progress)
            printPlan(plan, out)
            if (command == "plan") {
                printMissing(plan.missingIssues, out)
                out.println()
                out.println("Это предпросмотр — файлы не изменялись. Для выполнения запустите: panel-organizer apply --source \"${source.absolutePath}\"")
                if (plan.items.any { it.action == PlannedAction.ERROR }) 3 else 0
            } else {
                val summary = organizer.apply(plan, progress = progress)
                printSummary(summary, out)
                if (parsed.reportDir != null) {
                    runCatching {
                        val dir = File(parsed.reportDir).apply { mkdirs() }
                        val stamp = System.currentTimeMillis()
                        val csv = ReportWriter.writeCsv(File(dir, "report-$stamp.csv"), summary.items, summary.missingIssues)
                        val json = ReportWriter.writeJson(File(dir, "report-$stamp.json"), summary.items, summary.missingIssues)
                        out.println("Отчёты сохранены: ${csv.absolutePath}")
                        out.println("                  ${json.absolutePath}")
                    }.onFailure { err.println("Не удалось сохранить отчёт: ${it.message}") }
                }
                if (summary.errors > 0) 3 else 0
            }
        }.getOrElse {
            err.println("Ошибка: ${it.message ?: "неизвестная ошибка"}")
            1
        }
    }

    private fun printPlan(plan: OrganizerPlanResult, out: PrintStream) {
        out.println()
        out.println("План организации (${plan.items.size} файлов):")
        plan.items.forEach { item ->
            val org = item.organization
            val issue = if (org.issueNumber > 0.0) " ${org.issueNumber.toInt()}" else ""
            val arc = if (org.storyArc.isNotBlank()) " / ${org.storyArc}" else ""
            val status = when (item.action) {
                PlannedAction.MOVE -> "ПЕРЕМЕСТИТЬ"
                PlannedAction.COPY -> "КОПИРОВАТЬ"
                PlannedAction.SKIP_ALREADY_ORGANIZED -> "НА МЕСТЕ"
                PlannedAction.SKIP_DUPLICATE -> "ДУБЛИКАТ"
                PlannedAction.ERROR -> "ОШИБКА"
            }
            out.println("[$status] ${org.seriesName}$issue$arc  (${org.status.label}: ${org.source})")
            out.println("    ${item.file.absolutePath}")
            out.println(" -> ${item.destination.absolutePath}")
            item.notes.forEach { out.println("    • $it") }
            item.error?.let { out.println("    ! $it") }
            if (org.note.isNotBlank()) out.println("    i ${org.note}")
        }
        if (plan.items.any { it.organization.status == MetadataStatus.ERROR }) {
            out.println()
            out.println("Подсказка: часть источников недоступна. Команда `panel-organizer check` покажет, какие именно сервисы не отвечают и почему.")
        }
    }

    private fun printSummary(summary: RunSummary, out: PrintStream) {
        out.println()
        out.println("Результат:")
        summary.items.forEach { item ->
            out.println("[${item.status.label}] ${item.finalDestination.absolutePath}${if (item.message.isNotBlank()) " — ${item.message}" else ""}")
        }
        out.println()
        out.println("Итого: перемещено ${summary.moved}, скопировано ${summary.copied}, пропущено ${summary.skipped}, дубликатов ${summary.duplicates}, ошибок ${summary.errors}")
        if (summary.cancelled) out.println("Операция была отменена пользователем.")
        summary.undoManifestFile?.let { out.println("Манифест отмены: ${it.absolutePath}") }
        summary.reportCsvFile?.let { out.println("Отчёт CSV: ${it.absolutePath}") }
        summary.reportJsonFile?.let { out.println("Отчёт JSON: ${it.absolutePath}") }
        printMissing(summary.missingIssues, out)
    }

    private fun printMissing(missing: Map<String, List<Int>>, out: PrintStream) {
        if (missing.isEmpty()) return
        out.println()
        out.println("Неполные истории (для полноты не хватает выпусков):")
        missing.forEach { (arc, numbers) ->
            out.println("  «$arc»: ${numbers.joinToString(", ") { "#$it" }}")
        }
    }

    fun printHelp(out: PrintStream) {
        out.println(
            """
            PanelReader Organizer $VERSION — автоорганизация комиксов на ПК

            Использование:
              panel-organizer                         открыть графический интерфейс
              panel-organizer plan  --source <папка> [опции]
                                                      показать план без изменения файлов
              panel-organizer apply --source <папка> [опции]
                                                      выполнить организацию (переместить/скопировать)
              panel-organizer undo  <undo-....json>   отменить перемещения по манифесту
              panel-organizer check                   проверить доступность Википедии (EN/RU) и OpenLibrary
              panel-organizer version | --help

            Опции:
              --source <папка>      исходная папка с комиксами (CBZ/CBR/PDF, рекурсивно)
              --target <папка>      целевая папка (по умолчанию совпадает с исходной)
              --copy                копировать файлы вместо перемещения
              --offline             не обращаться к Википедии и OpenLibrary (только ComicInfo.xml и папки)
              --sort <режим>        series-arc (по умолчанию) | series | arc
              --rename <режим>      series-issue (по умолчанию) | series-issue-title | keep
              --no-rename           оставить исходные имена файлов (то же, что --rename keep)
              --keep-empty-dirs     не удалять пустые папки после перемещения
              --report <папка>      дополнительно сохранить CSV и JSON отчёты в указанную папку

            Примеры:
              panel-organizer plan --source "D:\Comics"
              panel-organizer apply --source "D:\Comics" --target "D:\Comics\Sorted"
              panel-organizer apply --source "D:\Comics" --offline --sort series --no-rename
              panel-organizer undo "D:\Comics\Sorted\.panel-organizer\undo-1700000000000.json"
              panel-organizer check

            Если интернет работает, а метаданные не находятся: выполните `check` — он покажет,
            какой сервис (Википедия EN/RU или OpenLibrary) недоступен и с какой ошибкой.
            Запуск через panel-organizer-cli.bat включает поддержку системного прокси Windows.
            Для работы без сети используйте --offline (ComicInfo.xml и структура папок).

            Коды возврата: 0 — успешно, 1 — фатальная ошибка, 2 — неверные аргументы,
                           3 — были ошибки по отдельным файлам или сервисам.
            """.trimIndent()
        )
    }

    data class ParsedOptions(
        val source: String? = null,
        val target: String? = null,
        val offline: Boolean = false,
        val copy: Boolean = false,
        val keepEmptyDirs: Boolean = false,
        val reportDir: String? = null,
        val sortMode: SortMode = SortMode.SERIES_AND_ARC,
        val renameMode: RenameMode = RenameMode.SERIES_ISSUE,
        val help: Boolean = false,
        val error: String? = null,
    )

    fun parseOptions(args: List<String>): ParsedOptions {
        var result = ParsedOptions()
        var i = 0
        fun needValue(option: String): String? {
            if (i + 1 >= args.size) {
                result = result.copy(error = "Опция $option требует значения")
                return null
            }
            i++
            return args[i]
        }
        while (i < args.size) {
            val arg = args[i]
            when (arg) {
                "--source" -> { val v = needValue(arg) ?: return result; result = result.copy(source = v) }
                "--target" -> { val v = needValue(arg) ?: return result; result = result.copy(target = v) }
                "--report" -> { val v = needValue(arg) ?: return result; result = result.copy(reportDir = v) }
                "--copy" -> result = result.copy(copy = true)
                "--offline" -> result = result.copy(offline = true)
                "--keep-empty-dirs" -> result = result.copy(keepEmptyDirs = true)
                "--no-rename" -> result = result.copy(renameMode = RenameMode.KEEP)
                "--help", "-h" -> result = result.copy(help = true)
                "--sort" -> {
                    val v = needValue(arg) ?: return result
                    val mode = when (v.lowercase()) {
                        "series-arc", "series_arc", "both" -> SortMode.SERIES_AND_ARC
                        "series" -> SortMode.SERIES_ONLY
                        "arc" -> SortMode.ARC_ONLY
                        else -> { result = result.copy(error = "Неизвестный режим --sort: $v (ожидается series-arc, series или arc)"); return result }
                    }
                    result = result.copy(sortMode = mode)
                }
                "--rename" -> {
                    val v = needValue(arg) ?: return result
                    val mode = when (v.lowercase()) {
                        "keep" -> RenameMode.KEEP
                        "series-issue", "series_issue" -> RenameMode.SERIES_ISSUE
                        "series-issue-title", "series_issue_title" -> RenameMode.SERIES_ISSUE_TITLE
                        else -> { result = result.copy(error = "Неизвестный режим --rename: $v (ожидается series-issue, series-issue-title или keep)"); return result }
                    }
                    result = result.copy(renameMode = mode)
                }
                else -> {
                    result = result.copy(error = "Неизвестная опция: $arg")
                    return result
                }
            }
            i++
        }
        return result
    }
}
