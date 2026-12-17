package com.svdatcore.datload.desktop.deeplink

import com.svdatcore.core.util.desktop.WindowsRegistry.getValueInRegistry
import com.svdatcore.core.util.desktop.WindowsRegistry.removePathInRegistry
import com.svdatcore.core.util.desktop.WindowsRegistry.setValueInRegistry
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import io.kotest.core.annotation.EnabledCondition
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.spec.Spec
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.util.UUID
import kotlin.reflect.KClass

private const val COMMAND = "\"C:\\Datload\\Datload.exe\" \"%1\""
private const val OTHER_COMMAND = "\"C:\\Other\\other.exe\" \"%1\""

class OnWindows : EnabledCondition {
    override fun evaluate(kclass: KClass<out Spec>): Boolean = Platform.isWindows()
}

/**
 * works in a key of its own, the associations of this computer are not touched
 */
@EnabledIf(OnWindows::class)
class WindowsTorrentAssociationTest : FunSpec({
    val root = "HKCU\\Software\\DatloadTests-${UUID.randomUUID()}"
    val association = WindowsTorrentAssociation(COMMAND, classes = root, allClasses = root)
    afterTest { removePathInRegistry(root) }
    fun magnetCommand() = getValueInRegistry("$root\\magnet\\shell\\open\\command", null)
    fun fileCommand() = getValueInRegistry("$root\\Datload.Torrent\\shell\\open\\command", null)
    fun offeredForFiles() = getValueInRegistry("$root\\.torrent\\OpenWithProgids", "Datload.Torrent") != null

    test("opens the links and is offered for the files") {
        association.register()
        magnetCommand() shouldBe COMMAND
        getValueInRegistry("$root\\magnet", "URL Protocol") shouldBe ""
        fileCommand() shouldBe COMMAND
        offeredForFiles() shouldBe true
        getValueInRegistry("$root\\.torrent", null) shouldBe "Datload.Torrent"

        association.unregister()
        magnetCommand() shouldBe null
        fileCommand() shouldBe null
        offeredForFiles() shouldBe false
        getValueInRegistry("$root\\.torrent", null) shouldBe null
    }

    test("another torrent app keeps its links") {
        setValueInRegistry("$root\\magnet\\shell\\open\\command", null, OTHER_COMMAND)
        setValueInRegistry("$root\\.torrent", null, "Other.Torrent")
        association.register()
        magnetCommand() shouldBe OTHER_COMMAND
        getValueInRegistry("$root\\.torrent", null) shouldBe "Other.Torrent"

        association.unregister()
        magnetCommand() shouldBe OTHER_COMMAND
        getValueInRegistry("$root\\.torrent", null) shouldBe "Other.Torrent"
    }
})
