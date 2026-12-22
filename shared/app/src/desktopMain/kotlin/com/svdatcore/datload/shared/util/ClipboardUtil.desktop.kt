package com.svdatcore.datload.shared.util

import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection

actual object ClipboardUtil {
    private val clipboard get() = Toolkit.getDefaultToolkit().systemClipboard

    /** the text of the last [copy], which does not come from another program */
    @Volatile
    var textCopiedHere: String? = null
        private set

    actual fun copy(text: String) {
        textCopiedHere = text
        runCatching {
            clipboard.setContents(StringSelection(text), null)
        }
    }

    actual fun read(): String? {
        return runCatching {
            clipboard.getData(DataFlavor.stringFlavor) as? String
        }.getOrNull()
    }
}
