package com.svdatcore.core.util.startup

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import javax.xml.parsers.DocumentBuilderFactory

class MacOSStartupDesktopTest : FunSpec({
    fun textsOf(plist: String): List<String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(plist.byteInputStream())
        val texts = document.getElementsByTagName("string")
        return List(texts.length) { texts.item(it).textContent }
    }

    listOf(
        "/Applications/Datload.app/Contents/MacOS/Datload",
        "/Users/lea/R&D <test> &amp;/Datload.app/Contents/MacOS/Datload",
    ).forEach { path ->
        test("launchctl can read the path $path") {
            val startup = MacOSStartupDesktop(name = "Datload", path = path, args = listOf("--background"))
            textsOf(startup.plistContent()) shouldContainExactly listOf(
                "Datload.startup", "/usr/bin/open", "-a", path, "--args", "--background", "Aqua",
            )
        }
    }
})
