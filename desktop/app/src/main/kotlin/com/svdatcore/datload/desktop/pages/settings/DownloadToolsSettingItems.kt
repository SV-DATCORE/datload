package com.svdatcore.datload.desktop.pages.settings

import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.datload.desktop.antivirus.AntivirusCommand
import com.svdatcore.datload.desktop.storage.DownloadToolsStorage
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.configurable.item.BooleanConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.StringConfigurable
import com.svdatcore.datload.shared.util.asToggledStringSource

object DownloadToolsSettingItems {
    fun isClipboardWatched(storage: DownloadToolsStorage) = BooleanConfigurable(
        title = Res.string.settings_watch_clipboard.asStringSource(),
        description = Res.string.settings_watch_clipboard_description.asStringSource(),
        backedBy = storage.isClipboardWatched,
        describe = { it.asToggledStringSource() },
    )

    fun isAntivirusEnabled(storage: DownloadToolsStorage) = BooleanConfigurable(
        title = Res.string.settings_antivirus.asStringSource(),
        description = Res.string.settings_antivirus_description.asStringSource(),
        backedBy = storage.isAntivirusEnabled,
        describe = { isEnabled ->
            if (isEnabled && storage.settings.value.antivirus() == null) {
                Res.string.settings_antivirus_missing.asStringSource()
            } else {
                isEnabled.asToggledStringSource()
            }
        },
    )

    fun antivirusCommand(storage: DownloadToolsStorage) = StringConfigurable(
        title = Res.string.settings_antivirus_command.asStringSource(),
        description = Res.string.settings_antivirus_command_description.asStringSource(),
        backedBy = storage.antivirusCommand,
        validate = { it.isBlank() || AntivirusCommand.parse(it) != null },
        describe = {
            if (it.isBlank()) Res.string.settings_antivirus_command_default.asStringSource() else it.asStringSource()
        },
    )
}
