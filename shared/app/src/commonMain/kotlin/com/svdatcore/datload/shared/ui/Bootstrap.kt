package com.svdatcore.datload.shared.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.storage.appsettings.BaseAppSettingsStorage
import com.svdatcore.datload.shared.ui.configurable.ConfigurableRendererRegistry
import com.svdatcore.datload.shared.ui.configurable.LocalConfigurationRendererRegistry
import com.svdatcore.datload.shared.util.LocalUseRelativeDateTime
import com.svdatcore.datload.shared.util.ProvideSizeAndSpeedUnit
import com.svdatcore.core.util.compose.IIconResolver
import com.svdatcore.core.util.compose.LocalIconFromUriResolver


@Composable
fun ProvideCommonSettings(
    appSettings: BaseAppSettingsStorage,
    iconProvider: IIconResolver,
    configurableRendererRegistry: ConfigurableRendererRegistry,
    content: @Composable () -> Unit,
) {
    val useNativeDateTime by appSettings.useRelativeDateTime.collectAsState()
    CompositionLocalProvider(
        LocalUseRelativeDateTime provides useNativeDateTime,
        LocalIconFromUriResolver provides iconProvider,
        LocalConfigurationRendererRegistry provides configurableRendererRegistry,
    ) {
        content()
    }
}

@Composable
fun ProvideSizeUnits(
    appRepository: BaseAppRepository,
    content: @Composable () -> Unit,
) {
    ProvideSizeAndSpeedUnit(
        sizeUnitConfig = appRepository.sizeUnit.collectAsState().value,
        speedUnitConfig = appRepository.speedUnit.collectAsState().value,
        content = content
    )
}
