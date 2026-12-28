plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

version = "1.0.1"

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("panelreader.desktop.MainKt")
    applicationName = "panel-organizer"
    applicationDefaultJvmArgs = listOf(
        "-Dfile.encoding=UTF-8",
        "-Dstdout.encoding=UTF-8",
        "-Dstderr.encoding=UTF-8",
        // Use the Windows/system proxy settings (VPN/proxy apps), otherwise Java connects directly.
        "-Djava.net.useSystemProxies=true",
    )
}

dependencies {
    implementation("org.json:json:20240303")
    implementation("com.github.junrar:junrar:7.5.5")

    testImplementation("junit:junit:4.13.2")
}

val isWindows = System.getProperty("os.name").lowercase().contains("win")
val javaHome = System.getProperty("java.home")
val jpackageTool = File(javaHome, if (isWindows) "bin/jpackage.exe" else "bin/jpackage")
val appImageDir = layout.buildDirectory.dir("jpackage/PanelReader Organizer")
val osSuffix = if (isWindows) {
    "windows-x64"
} else {
    System.getProperty("os.name").lowercase().replace(Regex("[^a-z0-9]+"), "-") + "-" + System.getProperty("os.arch")
}

/**
 * Builds a self-contained app image with a bundled Java runtime using JDK jpackage.
 * The generated "PanelReader Organizer" folder runs without a separately installed Java.
 */
tasks.register<Exec>("packageAppImage") {
    group = "distribution"
    description = "Builds a self-contained desktop app image (jpackage)"
    dependsOn("installDist")
    val inputDir = layout.buildDirectory.dir("install/panel-organizer/lib")
    val destDir = layout.buildDirectory.dir("jpackage")
    doFirst {
        destDir.get().asFile.deleteRecursively()
        if (!jpackageTool.exists()) {
            throw GradleException("jpackage не найден: ${jpackageTool.absolutePath}. Используйте JDK 17 (Temurin).")
        }
    }
    commandLine(
        jpackageTool.absolutePath,
        "--type", "app-image",
        "--name", "PanelReader Organizer",
        "--app-version", project.version.toString(),
        "--vendor", "PanelReader",
        "--input", inputDir.get().asFile.absolutePath,
        "--main-jar", "desktop-${project.version}.jar",
        "--main-class", "panelreader.desktop.MainKt",
        "--dest", destDir.get().asFile.absolutePath,
        "--java-options", "-Dfile.encoding=UTF-8",
        "--java-options", "-Dstdout.encoding=UTF-8",
        "--java-options", "-Dstderr.encoding=UTF-8",
        "--java-options", "-Djava.net.useSystemProxies=true",
    )
    doLast {
        val appDir = appImageDir.get().asFile
        if (!appDir.isDirectory) throw GradleException("jpackage не создал папку ${appDir.absolutePath}")
        if (isWindows) {
            // jpackage's app-image launcher has no console; copy java.exe from the same JDK into the
            // bundled runtime so the .bat CLI launcher can attach to a terminal and print output.
            val sourceJava = File(javaHome, "bin/java.exe")
            if (sourceJava.isFile) {
                val runtimeBin = File(appDir, "runtime/bin").apply { mkdirs() }
                sourceJava.copyTo(File(runtimeBin, "java.exe"), overwrite = true)
            }
        }
        val cliBat = File(appDir, "panel-organizer-cli.bat")
        cliBat.writeText(
            listOf(
                "@echo off",
                "chcp 65001 >nul",
                "\"%~dp0runtime\\bin\\java.exe\" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -Djava.net.useSystemProxies=true -cp \"%~dp0app\\*\" panelreader.desktop.MainKt %*",
                "",
            ).joinToString("\r\n"),
            Charsets.US_ASCII,
        )
        val readme = File(appDir, "README.txt")
        readme.writeText(
            "\uFEFF" + """
            Панель Органайзер ${project.version} — автоорганизация комиксов на ПК
            =========================================================

            Запуск графического интерфейса:
              дважды щёлкните "PanelReader Organizer.exe".
              Java устанавливать не нужно — среда выполнения уже внутри папки runtime.

            Что делает программа:
              • рекурсивно сканирует папку с CBZ, CBR, PDF, ZIP и RAR;
              • читает ComicInfo.xml из архивов (CBZ/ZIP и CBR/RAR), имя файла и структуру папок;
              • при включённом онлайн-поиске сверяет серию и сюжетную арку с Википедией (EN/RU)
                и OpenLibrary (ключи и аккаунты не нужны);
              • раскладывает файлы по папкам "Серия/Сюжетная арка" и переименовывает в
                "Серия #Номер.cbz" (или "Серия #Номер — Название.cbz");
              • сначала показывает план, изменения выполняются только после подтверждения;
              • не перезаписывает файлы: при совпадении имён с другим содержимым добавляет " (2)";
                идентичные файлы в целевой папке пропускает как дубликаты;
              • сохраняет отчёты CSV/JSON и манифест отмены в папке .panel-organizer
                целевой папки; перемещение можно отменить кнопкой или командой undo;
              • показывает, каких выпусков не хватает для полноты найденных историй
                (это подсказка, чтению не мешает).

            Командная строка (для опытных пользователей):
              panel-organizer-cli.bat --help
              panel-organizer-cli.bat plan  --source "D:\Comics"
              panel-organizer-cli.bat apply --source "D:\Comics" --target "D:\Sorted"
              panel-organizer-cli.bat apply --source "D:\Comics" --offline --sort series --no-rename
              panel-organizer-cli.bat undo  "D:\Sorted\.panel-organizer\undo-....json"
              panel-organizer-cli.bat check

            Важно:
              • "plan" ничего не меняет на диске, "apply" перемещает/копирует файлы;
              • копирование вместо перемещения: флажок "Копировать" или --copy;
              • интернет используется только для запросов к Википедии и OpenLibrary;
                флажок "Искать метаданные онлайн" или --offline отключает сеть полностью;
              • если пишет "нет связи с источником", хотя интернет работает: нажмите
                "Проверить сеть" (или выполните panel-organizer-cli.bat check) — программа
                покажет, какой сервис недоступен (Википедия EN/RU или OpenLibrary) и почему.
                Java теперь учитывает системный прокси Windows (VPN/прокси-приложения);
                если один из языков Википедии заблокирован, используется второй, а при
                недоступности Википедии всё равно пробуется OpenLibrary;
              • перед первой организацией ценных коллекций сделайте резервную копию.
            """.trimIndent(),
            Charsets.UTF_8,
        )
    }
}

tasks.register<Zip>("packageZip") {
    group = "distribution"
    description = "Packages the self-contained app image into a ZIP archive"
    dependsOn("packageAppImage")
    archiveFileName.set("PanelReader-Organizer-${project.version}-$osSuffix.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    // jpackage already puts everything into the "PanelReader Organizer" root folder.
    from(layout.buildDirectory.dir("jpackage"))
}
