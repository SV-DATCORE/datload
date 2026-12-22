package com.svdatcore.datload.shared.settings

import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.configurable.item.BooleanConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.IntConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.SizeConfigurable
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.asToggledStringSource
import com.svdatcore.datload.shared.util.convertPositiveSizeToHumanReadable
import com.svdatcore.datload.shared.util.quota.DataQuota
import com.svdatcore.datload.shared.util.quota.DataQuotaStorage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object DataQuotaSettings {
    fun isEnabled(storage: DataQuotaStorage, units: SizeAndSpeedUnitProvider) = BooleanConfigurable(
        title = Res.string.settings_data_quota.asStringSource(),
        description = Res.string.settings_data_quota_description.asStringSource(),
        backedBy = storage.isEnabled,
        describe = { isEnabled ->
            if (isEnabled) describeUsage(storage.quota.value, units) else false.asToggledStringSource()
        },
    )

    fun maxBytes(storage: DataQuotaStorage, units: SizeAndSpeedUnitProvider) = SizeConfigurable(
        title = Res.string.settings_data_quota_size.asStringSource(),
        description = Res.string.settings_data_quota_size_description.asStringSource(),
        backedBy = storage.maxBytes,
        range = DataQuota.MIN_MAX_BYTES..Long.MAX_VALUE,
        describe = { convertPositiveSizeToHumanReadable(it, units.sizeUnit.value) },
    )

    fun periodHours(storage: DataQuotaStorage) = IntConfigurable(
        title = Res.string.settings_data_quota_period.asStringSource(),
        description = Res.string.settings_data_quota_period_description.asStringSource(),
        backedBy = storage.periodHours,
        range = 1..DataQuota.MAX_PERIOD_HOURS,
        renderMode = IntConfigurable.RenderMode.TextField,
        describe = {
            Res.string.settings_data_quota_period_describe.asStringSourceWithARgs(
                Res.string.settings_data_quota_period_describe_createArgs(hours = "$it")
            )
        },
    )

    fun describeStop(quota: DataQuota): StringSource = Res.string.data_quota_reached_description.asStringSourceWithARgs(
        Res.string.data_quota_reached_description_createArgs(time = describeEnd(quota))
    )

    /** when the downloads continue */
    private fun describeEnd(quota: DataQuota): String {
        val end = Instant.ofEpochMilli(quota.periodEnd ?: return "").atZone(ZoneId.systemDefault())
        val format = if (end.toLocalDate() == LocalDate.now()) {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        } else {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
        }
        return format.format(end)
    }

    private fun describeUsage(quota: DataQuota, units: SizeAndSpeedUnitProvider): StringSource {
        // the usage of a period which is over is only erased by the next download
        val current = quota.receive(bytes = 0, now = System.currentTimeMillis())
        val received = convertPositiveSizeToHumanReadable(current.receivedBytes, units.sizeUnit.value).getString()
        val max = convertPositiveSizeToHumanReadable(current.maxBytes, units.sizeUnit.value).getString()
        if (current.periodEnd == null) {
            return Res.string.settings_data_quota_describe_usage.asStringSourceWithARgs(
                Res.string.settings_data_quota_describe_usage_createArgs(received = received, max = max)
            )
        }
        return Res.string.settings_data_quota_describe_usage_until.asStringSourceWithARgs(
            Res.string.settings_data_quota_describe_usage_until_createArgs(
                received = received,
                max = max,
                time = describeEnd(current),
            )
        )
    }
}
