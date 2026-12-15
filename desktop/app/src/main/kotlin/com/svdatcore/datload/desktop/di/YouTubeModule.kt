package com.svdatcore.datload.desktop.di

import com.svdatcore.core.util.platform.Arch
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.asDesktop
import com.svdatcore.core.util.platform.isWindows
import com.svdatcore.datload.desktop.repository.AppRepository
import com.svdatcore.datload.desktop.storage.DesktopDefinedPaths
import com.svdatcore.datload.desktop.storage.PageStatesStorage
import com.svdatcore.datload.desktop.youtube.download.SpeedLimits
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloader
import com.svdatcore.datload.desktop.youtube.metadata.MediaHostProbe
import com.svdatcore.datload.desktop.youtube.tools.SystemToolFinder
import com.svdatcore.datload.desktop.youtube.tools.ToolCatalog
import com.svdatcore.datload.desktop.youtube.tools.ToolInstaller
import com.svdatcore.datload.desktop.youtube.tools.YouTubeToolbox
import com.svdatcore.datload.desktop.youtube.ui.YouTubeComponents
import com.svdatcore.datload.desktop.youtube.ui.YouTubeDownloaderInUi
import com.svdatcore.datload.desktop.youtube.ytdlp.SystemCommandRunner
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeEngine
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeProxy
import com.svdatcore.datload.desktop.youtube.ytdlp.YtDlpEngine
import com.svdatcore.datload.shared.util.dns.AppDns
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import okhttp3.OkHttpClient
import org.koin.dsl.module

/**
 * The settings and the repositories need the list of the downloaders, so the downloader only asks for them when a
 * download starts: that's why several dependencies are injected lazily here.
 */
val youTubeModule = module {
    single { YouTubeProxy(get(), get(), get()) }
    single {
        YouTubeToolbox(
            catalog = ToolCatalog(Platform.asDesktop(), Arch.getCurrentArch()),
            installer = ToolInstaller(
                client = createToolsClient(get(), get()),
                folder = get<DesktopDefinedPaths>().youtubeToolsDir.toFile(),
            ),
            finder = SystemToolFinder(executableSuffix = if (Platform.isWindows()) ".exe" else ""),
        )
    }
    single<YouTubeEngine> {
        val toolbox by inject<YouTubeToolbox>()
        val proxy by inject<YouTubeProxy>()
        YtDlpEngine(
            tools = { toolbox.requireTools() },
            runner = SystemCommandRunner(),
            isReachable = MediaHostProbe(),
            environment = { proxy.environment() },
        )
    }
    single {
        val repository by inject<AppRepository>()
        YouTubeDownloader(
            engine = get(),
            speedLimits = SpeedLimits(globalLimit = flow { emitAll(repository.appliedSpeedLimit) }),
        )
    }
    single { YouTubeComponents(toolbox = get(), scope = get()) }
    single {
        YouTubeDownloaderInUi(
            downloader = get(),
            engine = get(),
            formatMemory = get<PageStatesStorage>().youtubeFormats,
            components = get(),
            sizeAndSpeedUnitProvider = get(),
        )
    }
}

/**
 * These files are programs that will run on this computer. The app's own client follows the "ignore SSL certificates"
 * setting, with which anybody on the network could replace both a program and its checksum: it isn't used here.
 * For the same reason a redirection can't leave HTTPS.
 */
private fun createToolsClient(proxy: YouTubeProxy, dns: AppDns): OkHttpClient {
    return proxy.applyTo(OkHttpClient.Builder()).dns(dns).followSslRedirects(false).build()
}
