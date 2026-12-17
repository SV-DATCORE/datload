import buildlogic.createCompileSdkVersion
import com.svdatcore.core.util.platform.Arch
import com.svdatcore.core.util.platform.Platform

plugins {
    id(MyPlugins.kotlinMultiplatform)
    id(MyPlugins.composeBase)
    id(Plugins.Kotlin.serialization)
    id(Plugins.Android.multiplatformLibrary)
    alias(libs.plugins.kover)
}

/**
 * The app is packaged on the system it is made for. Null where the engine does not exist (Windows on ARM): the app
 * then says that it can't download torrents on this computer.
 */
val desktopEngine = when (Platform.getCurrentPlatform() to Arch.getCurrentArch()) {
    Platform.Desktop.Windows to Arch.X64 -> libs.jlibtorrent.windows.x64
    Platform.Desktop.Linux to Arch.X64 -> libs.jlibtorrent.linux.x64
    Platform.Desktop.Linux to Arch.Arm64 -> libs.jlibtorrent.linux.arm64
    Platform.Desktop.MacOS to Arch.X64 -> libs.jlibtorrent.mac.x64
    Platform.Desktop.MacOS to Arch.Arm64 -> libs.jlibtorrent.mac.arm64
    else -> null
}

kotlin {
    jvm("desktop")
    android {
        compileSdk {
            version = createCompileSdkVersion(libs.versions.androidCompileSdk)
        }
        namespace = "com.svdatcore.datload.shared.torrent"
        minSdk = 26
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlin.coroutines.core)
            implementation(libs.kotlin.serialization.json)
            implementation(libs.arrow.core)
            implementation(libs.jlibtorrent.core)

            implementation(project(":downloader:core"))
            implementation(project(":downloader:monitor"))
            implementation(project(":shared:app"))
            implementation(project(":shared:utils"))
            implementation(project(":shared:resources"))
        }
        androidMain.dependencies {
            runtimeOnly(libs.jlibtorrent.android.arm64)
            runtimeOnly(libs.jlibtorrent.android.arm)
            runtimeOnly(libs.jlibtorrent.android.x64)
        }
        getByName("desktopMain").dependencies {
            desktopEngine?.let { runtimeOnly(it) }
        }
        getByName("desktopTest").dependencies {
            implementation(libs.kotest.runner)
            implementation(libs.kotest.assertions)
            implementation(libs.kotlin.coroutines.test)
            implementation(libs.okhttp.mockwebserver)
            implementation(libs.mockk)
        }
    }
}

tasks.named<Test>("desktopTest") {
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    // opt-in: downloads a real public torrent, see TorrentLiveTest
    providers.systemProperty("datload.torrent.live").orNull?.let { systemProperty("datload.torrent.live", it) }
}
