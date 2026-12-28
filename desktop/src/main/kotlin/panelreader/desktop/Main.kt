package panelreader.desktop

import java.awt.Font
import java.awt.GraphicsEnvironment
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlin.system.exitProcess
import panelreader.desktop.ui.OrganizerGui

fun main(args: Array<String>) {
    if (args.size == 1 && args[0] == "--gui-smoke") {
        exitProcess(runGuiSmoke())
    }
    if (args.isEmpty()) {
        launchGui()
    } else {
        exitProcess(OrganizerCli.run(args))
    }
}

/** Headless-friendly build check: constructs the window, verifies it is showing, and closes it. */
private fun runGuiSmoke(): Int {
    runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
    var ok = false
    var error: Throwable? = null
    try {
        SwingUtilities.invokeAndWait {
            try {
                val window = OrganizerGui()
                window.isVisible = true
                window.validate()
                ok = window.isShowing
                window.dispose()
            } catch (t: Throwable) {
                error = t
            }
        }
    } catch (t: Throwable) {
        error = t
    }
    return if (ok && error == null) {
        println("GUI smoke: OK")
        0
    } else {
        System.err.println("GUI smoke failed: ${error?.message ?: "window not showing"}")
        1
    }
}

private fun launchGui() {
    runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
    runCatching {
        val families = GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames.toSet()
        val preferred = when {
            "Segoe UI" in families -> "Segoe UI"
            "Noto Sans" in families -> "Noto Sans"
            "DejaVu Sans" in families -> "DejaVu Sans"
            else -> null
        }
        if (preferred != null) {
            UIManager.getDefaults().keys().toList().forEach { key ->
                val value = UIManager.get(key)
                if (value is Font) UIManager.put(key, Font(preferred, value.style, 13))
            }
        }
    }
    SwingUtilities.invokeLater {
        val window = OrganizerGui()
        window.isVisible = true
    }
}
