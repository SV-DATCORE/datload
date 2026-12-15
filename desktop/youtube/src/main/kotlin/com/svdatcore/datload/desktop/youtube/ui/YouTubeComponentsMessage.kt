package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import com.svdatcore.core.util.datasize.ConvertSizeConfig
import com.svdatcore.datload.desktop.youtube.tools.ToolboxState
import com.svdatcore.datload.desktop.youtube.tools.YouTubeTool
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.convertPositiveBytesToHumanReadable

/**
 * What to tell about the programs YouTube needs, nothing once they are here.
 */
object YouTubeComponentsMessage {
    fun canInstall(state: ToolboxState): Boolean = state is ToolboxState.Missing && state.toInstall.isNotEmpty()

    fun of(state: ToolboxState, sizeUnit: ConvertSizeConfig): List<StringSource> = when (state) {
        ToolboxState.Unknown, is ToolboxState.Ready -> emptyList()
        is ToolboxState.Installing -> listOf(installing(state, sizeUnit))
        is ToolboxState.Missing -> listOfNotNull(
            state.lastError?.let(::failed),
            needed(state, sizeUnit).takeIf { state.toInstall.isNotEmpty() },
            toInstallYourself(state.notProvided).takeIf { state.notProvided.isNotEmpty() },
        )
    }

    private fun installing(state: ToolboxState.Installing, sizeUnit: ConvertSizeConfig): StringSource {
        return Res.string.youtube_components_installing.asStringSourceWithARgs(
            Res.string.youtube_components_installing_createArgs(
                tool = state.tool.label,
                received = state.receivedBytes.asSize(sizeUnit),
                total = state.totalBytes.asSize(sizeUnit),
            )
        )
    }

    private fun failed(reason: String): StringSource {
        return Res.string.youtube_components_failed.asStringSourceWithARgs(
            Res.string.youtube_components_failed_createArgs(reason = reason)
        )
    }

    private fun needed(state: ToolboxState.Missing, sizeUnit: ConvertSizeConfig): StringSource {
        return Res.string.youtube_components_needed.asStringSourceWithARgs(
            Res.string.youtube_components_needed_createArgs(
                tools = state.toInstall.map { it.tool }.labels(),
                size = state.approximateBytes.asSize(sizeUnit),
            )
        )
    }

    private fun toInstallYourself(tools: List<YouTubeTool>): StringSource {
        return Res.string.youtube_components_to_install_yourself.asStringSourceWithARgs(
            Res.string.youtube_components_to_install_yourself_createArgs(tools = tools.labels())
        )
    }

    private fun List<YouTubeTool>.labels() = joinToString(", ") { it.label }
    private fun Long.asSize(unit: ConvertSizeConfig) = convertPositiveBytesToHumanReadable(this, unit) ?: "?"
}
