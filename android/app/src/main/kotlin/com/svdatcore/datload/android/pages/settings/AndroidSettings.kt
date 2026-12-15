package com.svdatcore.datload.android.pages.settings

import com.svdatcore.datload.android.pages.onboarding.permissions.DatloadPermissions
import com.svdatcore.datload.android.storage.AppSettingsStorage
import com.svdatcore.datload.android.ui.configurable.android.item.PermissionConfigurable
import com.svdatcore.datload.android.util.pagemanager.PermissionsPageManager
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.configurable.item.BooleanConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.ClickableConfigurable
import com.svdatcore.datload.shared.util.EmptyStringSource
import com.svdatcore.datload.shared.util.asToggledStringSource
import com.svdatcore.core.util.compose.asStringSource
import kotlinx.coroutines.flow.MutableStateFlow


object AndroidSettings {
    fun permissionSettings(
        permissionsPageManager: PermissionsPageManager
    ): ClickableConfigurable {
        return ClickableConfigurable(
            title = Res.string.permissions.asStringSource(),
            description = EmptyStringSource,
            onClick = {
                permissionsPageManager.openPermissionsPage(false)
            },
        )
    }

    fun ignoreBatteryOptimizations(): PermissionConfigurable {
        val permission = DatloadPermissions.BatteryOptimizationPermission
        return PermissionConfigurable(
            title = permission.title,
            description = permission.description,
            backedBy = MutableStateFlow(permission),
        )
    }
    fun cameraPermission(): PermissionConfigurable {
        val permission = DatloadPermissions.cameraPermission
        return PermissionConfigurable(
            title = permission.title,
            description = permission.description,
            backedBy = MutableStateFlow(permission),
        )
    }

    fun browserIconInLauncher(
        appSettingsStorage: AppSettingsStorage
    ): BooleanConfigurable {
        return BooleanConfigurable(
            title = Res.string.settings_browser_in_launcher.asStringSource(),
            description = Res.string.settings_browser_in_launcher_description.asStringSource(),
            backedBy = appSettingsStorage.browserIconInLauncher,
            describe = {
                it.asToggledStringSource()
            }
        )
    }
}
