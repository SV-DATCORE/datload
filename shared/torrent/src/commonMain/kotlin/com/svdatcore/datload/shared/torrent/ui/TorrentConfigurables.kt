package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.ui.configurable.item.StringConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.ToggleableSpeedLimitConfigurable
import com.svdatcore.datload.shared.util.EmptyStringSource
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.convertPositiveSpeedToHumanReadable
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The settings of one download, used when it is added and when it is edited.
 */
internal object TorrentConfigurables {
    fun speedLimit(limit: MutableStateFlow<Long>, units: SizeAndSpeedUnitProvider): Configurable<*> {
        return ToggleableSpeedLimitConfigurable(
            Res.string.download_item_settings_speed_limit.asStringSource(),
            Res.string.download_item_settings_speed_limit_description.asStringSource(),
            backedBy = limit,
            describe = {
                if (it == 0L) Res.string.unlimited.asStringSource()
                else convertPositiveSpeedToHumanReadable(it, units.speedUnit.value).asStringSource()
            },
        )
    }

    fun downloadPage(page: MutableStateFlow<String>): Configurable<*> {
        return StringConfigurable(
            Res.string.download_item_settings_download_page.asStringSource(),
            Res.string.download_item_settings_download_page_description.asStringSource(),
            backedBy = page,
            describe = { EmptyStringSource },
        )
    }
}
