package panelreader.desktop.ui

import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicLong
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JProgressBar
import javax.swing.JScrollPane
import javax.swing.JSplitPane
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.table.DefaultTableCellRenderer
import javax.swing.table.DefaultTableModel
import panelreader.desktop.core.ComicOrganizer
import panelreader.desktop.core.ExecutedItem
import panelreader.desktop.core.ExecutionStatus
import panelreader.desktop.core.MetadataStatus
import panelreader.desktop.core.NetworkDiagnostics
import panelreader.desktop.core.OfflineMetadataLookup
import panelreader.desktop.core.OrganizerOptions
import panelreader.desktop.core.OrganizerPlanResult
import panelreader.desktop.core.PlannedAction
import panelreader.desktop.core.RenameMode
import panelreader.desktop.core.ReportWriter
import panelreader.desktop.core.RunSummary
import panelreader.desktop.core.SortMode
import panelreader.desktop.core.UndoManager

class OrganizerGui : JFrame("Панель Органайзер — автоорганизация комиксов") {

    private val sourceField = JTextField(48)
    private val targetField = JTextField(48)
    private val onlineCheck = JCheckBox("Искать метаданные онлайн (Википедия EN/RU, OpenLibrary)", true)
    private val renameCheck = JCheckBox("Переименовывать файлы", true)
    private val cleanupCheck = JCheckBox("Удалять пустые папки после перемещения", true)
    private val copyCheck = JCheckBox("Копировать (иначе перемещать)", false)
    private val sortCombo = JComboBox(SortMode.entries.toTypedArray())
    private val renameCombo = JComboBox(RenameMode.entries.toTypedArray()).apply { selectedItem = RenameMode.SERIES_ISSUE }
    private val analyzeButton = JButton("Анализ (предпросмотр)")
    private val applyButton = JButton("Выполнить")
    private val undoButton = JButton("Отменить перемещение")
    private val reportButton = JButton("Сохранить отчёт…")
    private val checkNetworkButton = JButton("Проверить сеть")
    private val progressBar = JProgressBar(0, 100).apply { isStringPainted = true }
    private val statusLabel = JLabel("Готово")
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

    private val tableModel = object : DefaultTableModel(
        arrayOf("Статус", "Серия", "Выпуск", "История", "Год", "Проверка", "Исходный файл", "Назначение", "Примечание"),
        0,
    ) {
        override fun isCellEditable(row: Int, column: Int): Boolean = false
    }
    private val table = JTable(tableModel)
    private val logArea = JTextArea(8, 120).apply {
        isEditable = false
        font = Font(Font.MONOSPACED, Font.PLAIN, 12)
        lineWrap = false
    }

    private var lastPlan: OrganizerPlanResult? = null
    private var lastSummary: RunSummary? = null
    private var lastManifest: File? = null
    private var lastOptions: OrganizerOptions? = null
    private var busy = false

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        minimumSize = Dimension(1120, 700)
        setSize(1300, 840)
        setLocationRelativeTo(null)

        val header = JLabel(
            "<html><span style='font-size:15pt'><b>Панель Органайзер</b></span><br>" +
                "<span style='color:#666666'>Автоорганизация комиксов на ПК: ComicInfo.xml, структура папок, " +
                "Википедия (EN/RU) и OpenLibrary. Сначала «Анализ», затем «Выполнить» — файлы меняются только после подтверждения.</span></html>"
        )

        val controls = JPanel(GridBagLayout())
        val gbc = GridBagConstraints().apply {
            insets = Insets(3, 4, 3, 4)
            anchor = GridBagConstraints.WEST
            fill = GridBagConstraints.HORIZONTAL
        }

        fun addRow(y: Int, label: String, field: JTextField, button: JButton) {
            gbc.gridy = y
            gbc.gridx = 0
            gbc.weightx = 0.0
            controls.add(JLabel(label), gbc)
            gbc.gridx = 1
            gbc.weightx = 1.0
            controls.add(field, gbc)
            gbc.gridx = 2
            gbc.weightx = 0.0
            controls.add(button, gbc)
        }

        val browseSource = JButton("Обзор…")
        val browseTarget = JButton("Обзор…")
        addRow(0, "Исходная папка:", sourceField, browseSource)
        addRow(1, "Целевая папка:", targetField, browseTarget)

        gbc.gridy = 2
        gbc.gridx = 1
        gbc.gridwidth = 2
        gbc.weightx = 1.0
        controls.add(
            JLabel("Целевая папка не обязательна: если пусто — сортировка выполняется на месте (в исходной папке)."),
            gbc,
        )
        gbc.gridwidth = 1

        val checksRow1 = JPanel(FlowLayout(FlowLayout.LEFT, 14, 0)).apply {
            add(onlineCheck)
            add(renameCheck)
        }
        gbc.gridy = 3
        gbc.gridx = 0
        gbc.gridwidth = 3
        gbc.weightx = 1.0
        controls.add(checksRow1, gbc)

        val checksRow2 = JPanel(FlowLayout(FlowLayout.LEFT, 14, 0)).apply {
            add(cleanupCheck)
            add(copyCheck)
        }
        gbc.gridy = 4
        gbc.gridx = 0
        gbc.gridwidth = 3
        gbc.weightx = 1.0
        controls.add(checksRow2, gbc)

        val combos = JPanel(FlowLayout(FlowLayout.LEFT, 10, 0)).apply {
            add(JLabel("Структура папок:"))
            add(sortCombo)
            add(Box.createHorizontalStrut(12))
            add(JLabel("Имена файлов:"))
            add(renameCombo)
        }
        gbc.gridy = 5
        gbc.gridx = 0
        gbc.gridwidth = 3
        gbc.weightx = 1.0
        controls.add(combos, gbc)

        val exampleRow = JLabel("Например: Uncanny X-Men/The Dark Phoenix Saga/Uncanny X-Men #130.cbz")
        gbc.gridy = 6
        gbc.gridx = 1
        gbc.gridwidth = 2
        gbc.weightx = 1.0
        controls.add(exampleRow, gbc)
        gbc.gridwidth = 1

        val buttonPanel = JPanel(BorderLayout(10, 0))
        val buttonRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 0)).apply {
            add(analyzeButton)
            add(applyButton)
            add(undoButton)
            add(reportButton)
            add(checkNetworkButton)
        }
        val progressPanel = JPanel(BorderLayout(0, 2)).apply {
            preferredSize = Dimension(340, 46)
            add(progressBar, BorderLayout.CENTER)
            add(statusLabel, BorderLayout.SOUTH)
        }
        buttonPanel.add(buttonRow, BorderLayout.WEST)
        buttonPanel.add(progressPanel, BorderLayout.EAST)

        val top = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            add(header)
            add(Box.createVerticalStrut(8))
            add(controls)
            add(Box.createVerticalStrut(8))
            add(buttonPanel)
            add(Box.createVerticalStrut(4))
        }

        table.autoResizeMode = JTable.AUTO_RESIZE_OFF
        table.rowHeight = 24
        table.fillsViewportHeight = true
        val widths = intArrayOf(105, 170, 65, 190, 55, 145, 300, 360, 280)
        widths.forEachIndexed { index, width -> table.columnModel.getColumn(index).preferredWidth = width }
        table.columnModel.getColumn(0).cellRenderer = StatusCellRenderer()

        val split = JSplitPane(
            JSplitPane.VERTICAL_SPLIT,
            JScrollPane(table),
            JScrollPane(logArea).apply { border = BorderFactory.createTitledBorder("Журнал") },
        ).apply {
            resizeWeight = 0.72
            dividerLocation = 500
            border = BorderFactory.createTitledBorder("План и результат")
        }

        val root = JPanel(BorderLayout(0, 10)).apply {
            border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
            add(top, BorderLayout.NORTH)
            add(split, BorderLayout.CENTER)
        }
        contentPane = root

        browseSource.addActionListener { chooseDirectory(sourceField.text.trim().ifBlank { null })?.let { sourceField.text = it.absolutePath } }
        browseTarget.addActionListener {
            val initial = targetField.text.trim().ifBlank { sourceField.text.trim().ifBlank { null } }
            chooseDirectory(initial)?.let { targetField.text = it.absolutePath }
        }
        renameCheck.addActionListener { updateButtons() }
        analyzeButton.addActionListener { startPlanning() }
        applyButton.addActionListener { startApplying() }
        undoButton.addActionListener { startUndo() }
        reportButton.addActionListener { saveReport() }
        checkNetworkButton.addActionListener { checkNetwork() }

        log("Выберите исходную папку с комиксами и нажмите «Анализ (предпросмотр)».")
        log("Поддерживаются CBZ, CBR, PDF и ZIP/RAR; папки сканируются рекурсивно.")
        updateButtons()
    }

    // -------------------------------------------------------------------------------------------
    // Actions
    // -------------------------------------------------------------------------------------------

    private fun buildOptions(): OrganizerOptions? {
        val sourceText = sourceField.text.trim()
        if (sourceText.isBlank()) {
            JOptionPane.showMessageDialog(this, "Укажите исходную папку с комиксами.", "Не выбрана папка", JOptionPane.WARNING_MESSAGE)
            return null
        }
        val source = File(sourceText)
        if (!source.isDirectory) {
            JOptionPane.showMessageDialog(this, "Исходная папка не найдена:\n${source.absolutePath}", "Ошибка", JOptionPane.ERROR_MESSAGE)
            return null
        }
        val target = targetField.text.trim().takeIf { it.isNotBlank() }?.let(::File) ?: source
        if (target.exists() && !target.isDirectory) {
            JOptionPane.showMessageDialog(this, "Целевой путь не является папкой:\n${target.absolutePath}", "Ошибка", JOptionPane.ERROR_MESSAGE)
            return null
        }
        return OrganizerOptions(
            sourceDir = source,
            targetDir = target,
            onlineLookup = onlineCheck.isSelected,
            sortMode = sortCombo.selectedItem as SortMode,
            renameMode = if (renameCheck.isSelected) renameCombo.selectedItem as RenameMode else RenameMode.KEEP,
            copyInsteadOfMove = copyCheck.isSelected,
            removeEmptyDirs = cleanupCheck.isSelected,
        )
    }

    private fun startPlanning() {
        if (busy) return
        val options = buildOptions() ?: return
        lastPlan = null
        lastSummary = null
        tableModel.rowCount = 0
        setBusy(true)
        statusLabel.text = "Сканирование…"
        progressBar.isIndeterminate = false
        progressBar.value = 0
        progressBar.string = "0%"
        log("Анализ: ${options.sourceDir.absolutePath} → ${options.targetDir.absolutePath}")
        log("Онлайн-поиск: ${if (options.onlineLookup) "Википедия (EN/RU) + OpenLibrary" else "выключен"} • структура: ${options.sortMode.label} • имена: ${options.renameMode.label}")

        val progress = progressUpdater()
        Thread {
            try {
                val organizer = ComicOrganizer(options)
                val plan = organizer.plan(progress = progress)
                ui {
                    lastPlan = plan
                    lastOptions = options
                    showPlan(plan)
                    setBusy(false)
                }
            } catch (t: Throwable) {
                ui {
                    log("Ошибка анализа: ${t.message ?: t.javaClass.simpleName}")
                    JOptionPane.showMessageDialog(this, "Ошибка анализа:\n${t.message ?: "неизвестная ошибка"}", "Ошибка", JOptionPane.ERROR_MESSAGE)
                    setBusy(false)
                }
            }
        }.start()
    }

    private fun startApplying() {
        if (busy) return
        val plan = lastPlan ?: return
        val options = lastOptions ?: return
        val moveCount = plan.items.count { it.action == PlannedAction.MOVE }
        val copyCount = plan.items.count { it.action == PlannedAction.COPY }
        if (moveCount + copyCount == 0) {
            JOptionPane.showMessageDialog(this, "Нет файлов для перемещения или копирования — всё уже организовано или пропущено.", "Нечего выполнять", JOptionPane.INFORMATION_MESSAGE)
            return
        }
        val actionWord = if (options.copyInsteadOfMove) "скопировать" else "переместить"
        val confirm = JOptionPane.showConfirmDialog(
            this,
            "Выполнить организацию?\n\n$actionWord файлов: ${moveCount + copyCount}\n" +
                "Пропустить (уже на месте): ${plan.items.count { it.action == PlannedAction.SKIP_ALREADY_ORGANIZED }}\n" +
                "Дубликатов: ${plan.items.count { it.action == PlannedAction.SKIP_DUPLICATE }}\n\n" +
                "Отчёт и манифест отмены будут сохранены в папке .panel-organizer целевой папки.",
            "Подтверждение",
            JOptionPane.YES_NO_OPTION,
            JOptionPane.QUESTION_MESSAGE,
        )
        if (confirm != JOptionPane.YES_OPTION) return

        setBusy(true)
        statusLabel.text = "Выполнение…"
        progressBar.value = 0
        progressBar.string = "0%"
        log("Выполнение: $actionWord ${moveCount + copyCount} файлов…")
        val progress = progressUpdater()
        Thread {
            try {
                val organizer = ComicOrganizer(options.copy(onlineLookup = false), OfflineMetadataLookup())
                val summary = organizer.apply(plan, progress = progress)
                ui {
                    showSummary(summary, options)
                    setBusy(false)
                }
            } catch (t: Throwable) {
                ui {
                    log("Ошибка выполнения: ${t.message ?: t.javaClass.simpleName}")
                    JOptionPane.showMessageDialog(this, "Ошибка выполнения:\n${t.message ?: "неизвестная ошибка"}", "Ошибка", JOptionPane.ERROR_MESSAGE)
                    setBusy(false)
                }
            }
        }.start()
    }

    private fun showSummary(summary: RunSummary, options: OrganizerOptions) {
        lastSummary = summary
        lastPlan = null // the plan is consumed; a new analysis is required for another run
        summary.undoManifestFile?.let { lastManifest = it }
        tableModel.rowCount = 0
        summary.items.forEach { fillRow(it) }
        log("Готово: перемещено ${summary.moved}, скопировано ${summary.copied}, пропущено ${summary.skipped}, дубликатов ${summary.duplicates}, ошибок ${summary.errors}.")
        summary.items.filter { it.status == ExecutionStatus.ERROR }.forEach { item ->
            log("Ошибка: ${item.plan.file.name} — ${item.message}")
        }
        summary.reportCsvFile?.let { log("Отчёт CSV: ${it.absolutePath}") }
        summary.reportJsonFile?.let { log("Отчёт JSON: ${it.absolutePath}") }
        summary.undoManifestFile?.let { log("Манифест отмены: ${it.absolutePath}") }
        statusLabel.text = "Выполнено: ${summary.processed} из ${summary.items.size}"
        progressBar.value = 100
        progressBar.string = "100%"

        val missingText = if (summary.missingIssues.isEmpty()) "" else buildString {
            append("\n\nНеполные истории (не критично для чтения):\n")
            summary.missingIssues.forEach { (arc, missing) ->
                append("• «$arc»: не хватает ${missing.joinToString(", ") { "#$it" }}\n")
            }
        }
        updateButtons()
        JOptionPane.showMessageDialog(
            this,
            "Организация завершена.\n\nПеремещено: ${summary.moved}\nСкопировано: ${summary.copied}\n" +
                "Пропущено: ${summary.skipped}\nДубликатов: ${summary.duplicates}\nОшибок: ${summary.errors}" +
                missingText +
                (summary.undoManifestFile?.let { "\n\nОтменить перемещение можно кнопкой «Отменить перемещение»." } ?: ""),
            "Готово",
            if (summary.errors > 0) JOptionPane.WARNING_MESSAGE else JOptionPane.INFORMATION_MESSAGE,
        )
    }

    private fun startUndo() {
        if (busy) return
        val manifest = lastManifest?.takeIf { it.isFile } ?: findLatestUndo()
        if (manifest == null) {
            JOptionPane.showMessageDialog(this, "Манифест отмены не найден. Он создаётся после перемещения в папке .panel-organizer.", "Отмена", JOptionPane.INFORMATION_MESSAGE)
            return
        }
        val confirm = JOptionPane.showConfirmDialog(
            this,
            "Вернуть файлы на исходные места по манифесту?\n${manifest.absolutePath}\n\nБудут возвращены только перемещённые файлы; скопированные файлы не удаляются.",
            "Отмена перемещения",
            JOptionPane.YES_NO_OPTION,
            JOptionPane.QUESTION_MESSAGE,
        )
        if (confirm != JOptionPane.YES_OPTION) return
        setBusy(true)
        statusLabel.text = "Отмена перемещения…"
        progressBar.isIndeterminate = true
        Thread {
            try {
                val result = UndoManager.undo(manifest)
                ui {
                    progressBar.isIndeterminate = false
                    progressBar.value = 0
                    progressBar.string = ""
                    log("Отмена перемещения: восстановлено ${result.restored}, пропущено ${result.skipped}, ошибок ${result.errors}.")
                    result.messages.forEach { log("  $it") }
                    statusLabel.text = "Отменено: восстановлено ${result.restored}"
                    JOptionPane.showMessageDialog(
                        this,
                        "Восстановлено файлов: ${result.restored}\nПропущено: ${result.skipped}\nОшибок: ${result.errors}" +
                            if (result.messages.isEmpty()) "" else "\n\n" + result.messages.take(8).joinToString("\n"),
                        "Отмена перемещения",
                        if (result.errors > 0) JOptionPane.WARNING_MESSAGE else JOptionPane.INFORMATION_MESSAGE,
                    )
                    lastManifest = null
                    lastSummary = null
                    lastPlan = null
                    tableModel.rowCount = 0
                    setBusy(false)
                }
            } catch (t: Throwable) {
                ui {
                    progressBar.isIndeterminate = false
                    log("Ошибка отмены: ${t.message ?: t.javaClass.simpleName}")
                    JOptionPane.showMessageDialog(this, "Не удалось отменить перемещение:\n${t.message ?: "неизвестная ошибка"}", "Ошибка", JOptionPane.ERROR_MESSAGE)
                    setBusy(false)
                }
            }
        }.start()
    }

    private fun saveReport() {
        if (busy) return
        val summary = lastSummary
        val plan = lastPlan
        if (summary == null && plan == null) return
        val initial = (lastOptions?.targetDir ?: sourceField.text.trim().takeIf { it.isNotBlank() }?.let(::File))
        val dir = chooseDirectory(initial?.absolutePath) ?: return
        val items: List<ExecutedItem> = summary?.items
            ?: plan!!.items.map { ExecutedItem(it, ExecutionStatus.PLANNED, it.destination) }
        val missing = summary?.missingIssues ?: plan!!.missingIssues
        runCatching {
            dir.mkdirs()
            val stamp = System.currentTimeMillis()
            val csv = ReportWriter.writeCsv(File(dir, "report-$stamp.csv"), items, missing)
            val json = ReportWriter.writeJson(File(dir, "report-$stamp.json"), items, missing)
            log("Отчёт сохранён: ${csv.absolutePath}")
            log("Отчёт сохранён: ${json.absolutePath}")
            JOptionPane.showMessageDialog(this, "Отчёты сохранены:\n${csv.absolutePath}\n${json.absolutePath}", "Отчёт", JOptionPane.INFORMATION_MESSAGE)
        }.onFailure {
            JOptionPane.showMessageDialog(this, "Не удалось сохранить отчёт:\n${it.message ?: "ошибка"}", "Ошибка", JOptionPane.ERROR_MESSAGE)
        }
    }

    // -------------------------------------------------------------------------------------------
    // Table / helpers
    // -------------------------------------------------------------------------------------------

    private fun checkNetwork() {
        if (busy) return
        checkNetworkButton.isEnabled = false
        log("Проверка сети: Википедия (EN/RU), OpenLibrary…")
        Thread {
            val checks = NetworkDiagnostics.checkAll()
            val proxy = NetworkDiagnostics.proxySummary()
            ui {
                log("Прокси Java: $proxy")
                checks.forEach { check ->
                    log((if (check.ok) "[OK] " else "[ОШИБКА] ") + "${check.name} — ${check.message}")
                }
                checkNetworkButton.isEnabled = true
                val failed = checks.filterNot { it.ok }
                val summary = buildString {
                    append("Прокси Java: $proxy\n\n")
                    checks.forEach { append((if (it.ok) "✓ " else "✗ ") + "${it.name}: ${it.message}\n") }
                    if (failed.isNotEmpty()) {
                        append(
                            "\nИнтернет может работать, а Википедия или OpenLibrary — быть недоступны " +
                                "из-за блокировки, VPN/прокси, антивируса с перехватом HTTPS или неверного времени. " +
                                "Для работы без сети снимите галочку «Искать метаданные онлайн» (или используйте --offline)."
                        )
                    } else {
                        append("\nВсе сервисы доступны.")
                    }
                }
                JOptionPane.showMessageDialog(
                    this,
                    summary,
                    "Проверка сети",
                    if (failed.isEmpty()) JOptionPane.INFORMATION_MESSAGE else JOptionPane.WARNING_MESSAGE,
                )
            }
        }.start()
    }

    private fun showPlanRows(plan: OrganizerPlanResult) {
        plan.items.forEach { item ->
            val actionLabel = when (item.action) {
                PlannedAction.MOVE -> "Переместить"
                PlannedAction.COPY -> "Копировать"
                PlannedAction.SKIP_ALREADY_ORGANIZED -> "На месте"
                PlannedAction.SKIP_DUPLICATE -> "Дубликат"
                PlannedAction.ERROR -> "Ошибка"
            }
            fillRow(ExecutedItem(item, ExecutionStatus.PLANNED, item.destination, actionLabel))
        }
    }

    private fun showPlan(plan: OrganizerPlanResult) {
        lastPlan = plan
        tableModel.rowCount = 0
        showPlanRows(plan)
        val moveCount = plan.items.count { it.action == PlannedAction.MOVE }
        val copyCount = plan.items.count { it.action == PlannedAction.COPY }
        val skipCount = plan.items.count { it.action == PlannedAction.SKIP_ALREADY_ORGANIZED }
        val dupCount = plan.items.count { it.action == PlannedAction.SKIP_DUPLICATE }
        val errCount = plan.items.count { it.action == PlannedAction.ERROR }
        log("План готов: файлов ${plan.items.size}; переместить $moveCount, скопировать $copyCount, уже на месте $skipCount, дубликатов $dupCount, ошибок $errCount.")
        plan.missingIssues.forEach { (arc, missing) ->
            log("Неполная история «$arc»: не хватает ${missing.joinToString(", ") { "#$it" }} (не критично для чтения).")
        }
        if (plan.items.isEmpty()) {
            log("В исходной папке не найдено поддерживаемых файлов (CBZ, CBR, PDF, ZIP, RAR).")
        }
        val unreachable = plan.items.filter { it.organization.status == MetadataStatus.ERROR }
        if (unreachable.isNotEmpty()) {
            log("Источники метаданных недоступны: ${unreachable.first().organization.note}")
            log("Нажмите «Проверить сеть» — программа покажет, какой сервис не отвечает и с какой ошибкой.")
        }
        statusLabel.text = "План готов: ${plan.items.size} файлов"
        progressBar.isIndeterminate = false
        progressBar.value = 100
        progressBar.string = "100%"
        updateButtons()
    }

    private fun fillRow(item: ExecutedItem) {
        val plan = item.plan
        val org = plan.organization
        val planStatus = when (item.plan.action) {
            PlannedAction.MOVE -> "Переместить"
            PlannedAction.COPY -> "Копировать"
            PlannedAction.SKIP_ALREADY_ORGANIZED -> "На месте"
            PlannedAction.SKIP_DUPLICATE -> "Дубликат"
            PlannedAction.ERROR -> "Ошибка"
        }
        val statusText = if (lastSummary == null) planStatus else item.status.label
        val issueText = if (org.issueNumber > 0.0) panelreader.desktop.core.OrganizationText.formatIssueLabel(org.issueNumber) else ""
        val yearText = if (org.chronologyYear > 0) org.chronologyYear.toString() else ""
        val noteText = buildList {
            addAll(plan.notes)
            if (item.message.isNotBlank()) add(item.message)
            if (plan.error != null) add(plan.error)
            if (org.note.isNotBlank()) add(org.note)
        }.joinToString(" • ")
        tableModel.addRow(
            arrayOf(
                statusText,
                org.seriesName,
                issueText,
                org.storyArc,
                yearText,
                org.status.label,
                plan.file.absolutePath,
                item.finalDestination.absolutePath,
                noteText,
            )
        )
    }

    private fun progressUpdater(): (Int, Int, String) -> Unit {
        val lastUpdate = AtomicLong(0L)
        return { done, total, label ->
            val now = System.currentTimeMillis()
            if (total <= 0 || done >= total || done == 0 || now - lastUpdate.get() >= 70) {
                lastUpdate.set(now)
                ui {
                    if (total > 0) {
                        progressBar.isIndeterminate = false
                        progressBar.maximum = total
                        progressBar.value = done.coerceIn(0, total)
                        progressBar.string = "$done / $total"
                    } else {
                        progressBar.isIndeterminate = true
                        progressBar.string = ""
                    }
                    if (label.isNotBlank()) statusLabel.text = label.take(64)
                }
            }
        }
    }

    private fun setBusy(value: Boolean) {
        busy = value
        updateButtons()
    }

    private fun updateButtons() {
        val planActions = lastPlan?.items?.count { it.action == PlannedAction.MOVE || it.action == PlannedAction.COPY } ?: 0
        analyzeButton.isEnabled = !busy
        applyButton.isEnabled = !busy && planActions > 0
        reportButton.isEnabled = !busy && (lastPlan != null || lastSummary != null)
        undoButton.isEnabled = !busy && (lastManifest?.isFile == true || findLatestUndo() != null)
        checkNetworkButton.isEnabled = !busy
        sourceField.isEnabled = !busy
        targetField.isEnabled = !busy
        onlineCheck.isEnabled = !busy
        renameCheck.isEnabled = !busy
        cleanupCheck.isEnabled = !busy
        copyCheck.isEnabled = !busy
        sortCombo.isEnabled = !busy
        renameCombo.isEnabled = !busy && renameCheck.isSelected
    }

    private fun findLatestUndo(): File? {
        val target = targetField.text.trim().takeIf { it.isNotBlank() }?.let(::File)
            ?: sourceField.text.trim().takeIf { it.isNotBlank() }?.let(::File)
            ?: return null
        return File(target, ".panel-organizer")
            .listFiles { file -> file.isFile && file.name.startsWith("undo-") && file.name.endsWith(".json") }
            ?.maxByOrNull { it.lastModified() }
    }

    private fun chooseDirectory(initialPath: String?): File? {
        val chooser = JFileChooser()
        chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        chooser.dialogTitle = "Выберите папку"
        if (!initialPath.isNullOrBlank()) {
            val initial = File(initialPath)
            if (initial.isDirectory) chooser.currentDirectory = initial
            else initial.parentFile?.takeIf { it.isDirectory }?.let { chooser.currentDirectory = it }
        }
        return if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }

    private fun log(message: String) {
        val line = "[${LocalTime.now().format(timeFormat)}] $message\n"
        ui {
            logArea.append(line)
            logArea.caretPosition = logArea.document.length
        }
    }

    private fun ui(block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) block() else SwingUtilities.invokeLater(block)
    }

    private class StatusCellRenderer : DefaultTableCellRenderer() {
        override fun getTableCellRendererComponent(
            table: JTable,
            value: Any?,
            isSelected: Boolean,
            hasFocus: Boolean,
            row: Int,
            column: Int,
        ): Component {
            val component = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column)
            if (!isSelected) {
                val text = value?.toString().orEmpty()
                val color = when {
                    text.contains("Ошиб") -> Color(0xFFFFD6D6.toInt())
                    text.contains("Дубликат") -> Color(0xFFFFE8C2.toInt())
                    text.contains("Перемест") || text.contains("Скопир") -> Color(0xFFD9F2D9.toInt())
                    text.contains("На месте") || text.contains("Пропущ") -> Color(0xFFE8E8E8.toInt())
                    text.contains("Переместить") || text.contains("Копировать") || text.contains("Запланир") -> Color(0xFFDCE8FF.toInt())
                    else -> table.background
                }
                component.background = color
                component.foreground = Color(0xFF1A1410.toInt())
            }
            return component
        }
    }
}
