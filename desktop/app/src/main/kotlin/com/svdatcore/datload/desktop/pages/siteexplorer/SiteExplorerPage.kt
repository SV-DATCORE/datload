package com.svdatcore.datload.desktop.pages.siteexplorer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pages.siteexplorer.SiteExplorerComponent
import com.svdatcore.datload.shared.pages.siteexplorer.SiteFileSelection
import com.svdatcore.datload.shared.ui.widget.*
import com.svdatcore.datload.shared.util.ClipboardUtil
import com.svdatcore.datload.shared.util.siteexplorer.SiteExploration
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors

@Composable
fun SiteExplorerPage(component: SiteExplorerComponent, describeFailure: (Throwable) -> StringSource) {
    val exploration by component.exploration.collectAsState()
    val selection by component.selection.collectAsState()
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AddressRow(component, isExploring = exploration?.isFinished == false)
        OptionsRow(component)
        ExplorationStatus(exploration, describeFailure)
        if (selection.files.isNotEmpty()) {
            FilterRow(component, selection)
        }
        SiteFileList(selection.visible, selection.chosen, component::choose, Modifier.weight(1f).fillMaxWidth())
        Footer(component, selection)
    }
}

@Composable
private fun AddressRow(component: SiteExplorerComponent, isExploring: Boolean) {
    val options by component.options.collectAsState()
    val canExplore = remember(options) { options.toRequest() != null }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        MyTextFieldWithIcons(
            text = options.address,
            onTextChange = component::setAddress,
            placeholder = "https://example.com/files/",
            modifier = Modifier.weight(1f).focusRequester(focusRequester).onPreviewKeyEvent {
                val isEnter = it.type == KeyEventType.KeyDown && (it.key == Key.Enter || it.key == Key.NumPadEnter)
                if (isEnter && canExplore) component.explore()
                isEnter
            },
            errorText = myStringResource(Res.string.invalid_url).takeIf { options.address.isNotBlank() && !canExplore },
            start = { MyTextFieldIcon(MyIcons.earth) },
            end = {
                MyTextFieldIcon(MyIcons.paste) { ClipboardUtil.read()?.let { component.setAddress(it.trim()) } }
            },
        )
        Spacer(Modifier.width(8.dp))
        if (isExploring) {
            ActionButton(myStringResource(Res.string.site_explorer_stop), onClick = component::stop)
        } else {
            ActionButton(
                myStringResource(Res.string.site_explorer_explore),
                enabled = canExplore,
                onClick = component::explore,
            )
        }
    }
}

@Composable
private fun OptionsRow(component: SiteExplorerComponent) {
    val options by component.options.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(myStringResource(Res.string.site_explorer_depth))
        Spacer(Modifier.width(8.dp))
        IntTextField(
            value = options.depth,
            onValueChange = component::setDepth,
            range = 0..SiteExplorerComponent.MAX_DEPTH,
            modifier = Modifier.width(64.dp),
            keyboardOptions = KeyboardOptions.Default,
        )
        Spacer(Modifier.width(4.dp))
        Help(myStringResource(Res.string.site_explorer_depth_description))
        Spacer(Modifier.width(24.dp))
        LabeledCheckBox(
            text = myStringResource(Res.string.site_explorer_folder_only),
            isChecked = options.isFolderOnly,
            onChange = component::setFolderOnly,
        )
    }
}

@Composable
private fun ExplorationStatus(exploration: SiteExploration?, describeFailure: (Throwable) -> StringSource) {
    if (exploration == null) {
        Text(myStringResource(Res.string.site_explorer_description))
        return
    }
    val failure = exploration.startFailure
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!exploration.isFinished) {
            LoadingIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        if (failure != null) {
            Text(describeFailure(failure).rememberString(), color = myColors.error)
        } else {
            Text(
                myStringResource(
                    Res.string.site_explorer_progress,
                    Res.string.site_explorer_progress_createArgs(
                        visited = "${exploration.visitedPages}",
                        known = "${exploration.knownPages}",
                        files = "${exploration.files.size}",
                    )
                )
            )
        }
    }
    if (exploration.isLimitReached) {
        Text(myStringResource(Res.string.site_explorer_limit_reached), color = myColors.warning)
    }
}

@Composable
private fun FilterRow(component: SiteExplorerComponent, selection: SiteFileSelection) {
    val everything = SiteFileSelection.Filter.Everything
    val names = buildMap<SiteFileSelection.Filter, String> {
        put(everything, "${myStringResource(Res.string.all)} (${selection.files.size})")
        selection.kinds.forEach {
            val name = it.category?.name ?: myStringResource(Res.string.site_explorer_other_files)
            put(SiteFileSelection.Filter.OfCategory(it.category?.id), "$name (${it.count})")
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Multiselect(
            selections = names.keys.toList(),
            selectedItem = selection.filter,
            onSelectionChange = component::setFilter,
            modifier = Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()),
            render = { Text(names[it].orEmpty(), maxLines = 1) },
        )
        Spacer(Modifier.width(8.dp))
        MyTextFieldWithIcons(
            text = selection.searched,
            onTextChange = component::setSearched,
            placeholder = myStringResource(Res.string.search),
            modifier = Modifier.width(180.dp),
            start = { MyTextFieldIcon(MyIcons.search) },
        )
    }
}

@Composable
private fun Footer(component: SiteExplorerComponent, selection: SiteFileSelection) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LabeledCheckBox(
            text = myStringResource(Res.string.select_all),
            isChecked = selection.isEverythingChosen,
            isEnabled = selection.visible.isNotEmpty(),
            onChange = component::chooseVisible,
        )
        Spacer(Modifier.weight(1f))
        ActionButton(
            text = "${myStringResource(Res.string.download)} (${selection.toDownload.size})",
            enabled = selection.toDownload.isNotEmpty(),
            onClick = component::download,
        )
        Spacer(Modifier.width(8.dp))
        ActionButton(myStringResource(Res.string.close), onClick = component.onClose)
    }
}

@Composable
private fun LabeledCheckBox(
    text: String,
    isChecked: Boolean,
    isEnabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.clickable(enabled = isEnabled) { onChange(!isChecked) }.padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(value = isChecked, onValueChange = onChange, enabled = isEnabled)
        Spacer(Modifier.width(8.dp))
        Text(text)
    }
}
