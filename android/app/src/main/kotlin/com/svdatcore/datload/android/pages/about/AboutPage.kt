package com.svdatcore.datload.android.pages.about

import androidx.compose.runtime.Composable


import androidx.compose.foundation.*
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.ui.WithContentAlpha
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.svdatcore.datload.android.ui.page.PageFooter
import com.svdatcore.datload.android.ui.page.PageHeader
import com.svdatcore.datload.android.ui.page.PageTitle
import com.svdatcore.datload.android.ui.page.PageUi
import com.svdatcore.datload.android.ui.page.createAlphaForHeader
import com.svdatcore.datload.android.ui.page.rememberHeaderAlpha
import com.svdatcore.datload.android.util.compose.useBack
import com.svdatcore.datload.shared.util.SharedConstants
import com.svdatcore.datload.shared.util.ui.widget.MyIcon
import com.svdatcore.datload.shared.ui.widget.IconActionButton
import com.svdatcore.datload.shared.ui.widget.Tooltip
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.LinkText
import com.svdatcore.datload.shared.ui.widget.TransparentIconActionButton
import com.svdatcore.datload.shared.util.AppVersion
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.theme.mySpacings
import com.svdatcore.core.util.URLOpener
import com.svdatcore.core.util.HttpUrlUtils
import com.svdatcore.core.util.compose.IconSource
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.dpToPx
import com.svdatcore.core.util.compose.resources.myStringResource

@Composable
fun AboutPage(
    onRequestShowOpenSourceLibraries: () -> Unit,
) {
    val state = rememberScrollState()
    var paddings by remember { mutableStateOf(PaddingValues.Zero) }
    val headerAlpha =
        createAlphaForHeader(state.value.toFloat(), paddings.calculateTopPadding().dpToPx(LocalDensity.current))
    val shape = myShapes.defaultRounded
    PageUi(
        header = {
            val onBack = useBack()
            PageHeader(
                leadingIcon = {
                    TransparentIconActionButton(
                        icon = MyIcons.back,
                        contentDescription = Res.string.back.asStringSource()
                    ) {
                        onBack?.onBackPressed()
                    }
                },
                headerTitle = {
                    PageTitle(myStringResource(Res.string.about))
                },
                modifier = Modifier
                    .background(
                        myColors.background.copy(
                            alpha = headerAlpha * 0.75f
                        )
                    )
                    .statusBarsPadding(),

            )
        },
        footer = {
            PageFooter {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = mySpacings.largeSpace)
                        .padding(bottom = mySpacings.largeSpace)
                        .border(1.dp, myColors.onBackground / 0.15f, shape)
                        .clip(shape)
                        .background(myColors.surface)
                ) {
                    Spacer(Modifier.height(mySpacings.largeSpace))
                    PoweredBySvDatcore(
                        Modifier
                            .fillMaxWidth()
                            .wrapContentWidth()
                    )
                    Spacer(Modifier.height(mySpacings.mediumSpace))
                    SocialAndLinks(
                        Modifier
                            .fillMaxWidth()
                            .wrapContentWidth(),
                        horizontalPadding = 8.dp,
                    )
                    Spacer(Modifier.height(mySpacings.mediumSpace))
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .background(myColors.onBackground / 0.05f)
                            .height(1.dp)
                    )
                    MainWebsite(Modifier)
                }
            }
        }
    ) {
        paddings = it.paddingValues
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(state)
                .padding(it.paddingValues),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = mySpacings.largeSpace),
            ) {
                AppIconAndVersion(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp)
                )
            }
            CreditsSection(
                modifier = Modifier
                    .fillMaxWidth(),
                onRequestShowOpenSourceLibraries = onRequestShowOpenSourceLibraries,
            )
        }
    }
}

@Composable
private fun AppIconAndVersion(
    modifier: Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(
            horizontal = 24.dp,
            vertical = 8.dp,
        )
    ) {
        val shape = RoundedCornerShape(16.dp)
        Image(
            MyIcons.appIcon.rememberPainter(),
            null,
            Modifier
                .shadow(12.dp, shape, spotColor = myColors.primary)
                .clip(shape)
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(myColors.primary, myColors.secondary)
                    ),
                    shape
                )
                .background(myColors.surface)
                .padding(16.dp)
                .size(52.dp)
        )
        Spacer(Modifier.size(16.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                SharedConstants.appDisplayName,
                fontSize = myTextSizes.lg,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            WithContentAlpha(0.75f) {
                Text(
                    myStringResource(
                        Res.string.version_n,
                        Res.string.version_n_createArgs(
                            value = AppVersion.get().toString(),
                        )
                    ),
                    fontSize = myTextSizes.base,
                )
            }
        }
    }
}


@Composable
fun MainWebsite(
    modifier: Modifier
) {
    val uriHandler = LocalUriHandler.current
    val websiteUrl = SharedConstants.projectWebsite
    val websiteDisplayName = remember(websiteUrl) {
        HttpUrlUtils.getHost(websiteUrl) ?: websiteUrl
    }
    Column(
        modifier
            .fillMaxWidth()
            .clickable {
                uriHandler.openUri(websiteUrl)
            }
            .padding(
                mySpacings.largeSpace
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = websiteDisplayName,
            color = myColors.info,
        )
    }
}

private const val SV_DATCORE_URL = "https://svdatcore.com"

/** SV DATCORE signature. Only "SV DATCORE" is a link; it never wraps (non-breaking space) and is never underlined. */
@Composable
private fun PoweredBySvDatcore(modifier: Modifier) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Powered by ")
        LinkText(
            text = "SV\u00A0DATCORE",
            link = SV_DATCORE_URL,
            showExternalIndicator = false,
            underlineOnHover = false,
        )
    }
}

@Composable
private fun SocialAndLinks(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .padding(
                horizontal = horizontalPadding,
            )
    ) {
        SocialSmallButton(
            MyIcons.earth,
            Res.string.visit_the_project_website.asStringSource(),
            onClick = {
                URLOpener.openUrl(SharedConstants.projectWebsite)
            }
        )
        SocialSmallButton(
            MyIcons.openSource,
            Res.string.view_the_source_code.asStringSource(),
            onClick = {
                URLOpener.openUrl(SharedConstants.projectSourceCode)
            }
        )
    }
}

@Composable
private fun CreditsSection(
    modifier: Modifier = Modifier,
    onRequestShowOpenSourceLibraries: () -> Unit,
) {
    Column(
        modifier
            .padding(horizontal = 16.dp)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val itemModifier = Modifier.fillMaxWidth()
        AboutPageListItemButton(
            itemModifier,
            icon = MyIcons.hearth,
            title = Res.string.this_is_a_free_and_open_source_software.asStringSource(),
            description = Res.string.view_the_source_code.asStringSource(),
            onClick = {
                URLOpener.openUrl(SharedConstants.projectSourceCode)
            }
        )
        AboutPageListItemButton(
            itemModifier,
            icon = MyIcons.openSource,
            title = Res.string.powered_by_open_source_software.asStringSource(),
            description = Res.string.view_the_open_source_licenses.asStringSource(),
            onClick = {
                onRequestShowOpenSourceLibraries()
            }
        )
    }
}

@Composable
private fun SocialSmallButton(
    icon: IconSource,
    title: StringSource,
    onClick: () -> Unit,
) {
    Tooltip(title) {
        IconActionButton(
            icon,
            contentDescription = title,
            onClick = onClick,
        )
    }
}

@Composable
private fun AboutPageListItemButton(
    modifier: Modifier,
    icon: IconSource,
    title: StringSource,
    description: StringSource,
    onClick: () -> Unit,
) {
    val shape = myShapes.defaultRounded
    Row(
        modifier
            .border(1.dp, myColors.onBackground / 0.15f, shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .background(myColors.surface)
            .padding(
                horizontal = 8.dp,
                vertical = 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MyIcon(
            icon = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                title.rememberString(),
                fontSize = myTextSizes.base,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            WithContentAlpha(0.75f) {
                Text(description.rememberString())
            }
        }
    }
}

