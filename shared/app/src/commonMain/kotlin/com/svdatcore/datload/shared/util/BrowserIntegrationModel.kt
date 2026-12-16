package com.svdatcore.datload.shared.util

import androidx.compose.runtime.Immutable
import com.svdatcore.core.util.compose.IconSource
import com.svdatcore.datload.shared.util.ui.icon.MyIcons

sealed class BrowserType(
    val code:String
){
    data object Firefox : BrowserType("firefox")
    data object Chrome : BrowserType("chrome")
    data object Opera : BrowserType("opera")
    data object Edge : BrowserType("edge")
}
fun BrowserType.getName():String{
    return when(this){
        BrowserType.Chrome -> "Google Chrome"
        BrowserType.Edge -> "Microsoft Edge"
        BrowserType.Firefox -> "Mozilla Firefox"
        BrowserType.Opera -> "Opera"
    }
}
fun BrowserType.getIcon(): IconSource {
    return when(this){
        BrowserType.Chrome -> MyIcons.browserGoogleChrome
        BrowserType.Edge -> MyIcons.browserMicrosoftEdge
        BrowserType.Firefox -> MyIcons.browserMozillaFirefox
        BrowserType.Opera -> MyIcons.browserOpera
    }
}
@Immutable
data class BrowserIntegrationModel(
    val type: BrowserType,
    /** Page of the extension in the store of the browser, or null when it has to be added by hand. */
    val url: String?,
)
