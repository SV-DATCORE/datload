package com.svdatcore.datload.desktop.antivirus

import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.datload.desktop.ui.widget.MessageDialogModel
import com.svdatcore.datload.desktop.ui.widget.icon
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.MessageDialogType
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.coroutineScope
import java.io.File

class ThreatWarningTest : FunSpec({
    val threat = ScanResult.Threat("Virus:DOS/Test_File")
    val alert = AntivirusAlert(downloadId = 1, file = File("folder", "a.exe"), result = threat)

    /** @return the windows shown when the user asks to delete the file */
    suspend fun windowsOf(isDeleted: Boolean): List<MessageDialogModel> {
        val windows = mutableListOf<MessageDialogModel>()
        coroutineScope {
            ThreatWarning(this, showDialog = { windows += it }, delete = { isDeleted }).warnAbout(alert, threat)
            windows.single().action!!.onClick()
        }
        return windows
    }

    test("nothing more is said once the file is deleted") {
        windowsOf(isDeleted = true).single().title shouldBe Res.string.antivirus_threat.asStringSource()
    }

    test("a file which is still there is told in a window, the main one may be closed") {
        val (_, failure) = windowsOf(isDeleted = false)
        failure.type shouldBe MessageDialogType.Error
        failure.action shouldBe null
        val texts = failure.description.shouldBeInstanceOf<StringSource.CombinedStringSource>().values
        texts shouldContain Res.string.antivirus_threat_not_deleted.asStringSource()
        texts shouldContain alert.file.path.asStringSource()
    }

    test("a danger does not look like an information") {
        MessageDialogType.Error.icon shouldBe MyIcons.warning
        MessageDialogType.Warning.icon shouldBe MyIcons.warning
        MessageDialogType.Info.icon shouldBe MyIcons.info
    }
})
