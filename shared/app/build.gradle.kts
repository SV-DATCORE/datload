import buildlogic.BrowserExtensionStores
import buildlogic.createCompileSdkVersion
import buildlogic.versioning.getAppDataDirName
import buildlogic.versioning.getAppName
import buildlogic.versioning.getAppVersionString
import buildlogic.versioning.getApplicationPackageName
import buildlogic.versioning.getAppDeeplinkSchema
import buildlogic.versioning.getPrettifiedAppName


plugins {
    id(MyPlugins.kotlinMultiplatform)
    id(MyPlugins.composeBase)
    id(Plugins.Kotlin.serialization)
    id(Plugins.Android.multiplatformLibrary)
    id(Plugins.buildConfig)
    id(Plugins.ksp)
}
kotlin {
    jvm("desktop")
    android {
        compileSdk {
            version = createCompileSdkVersion(libs.versions.androidCompileSdk)
        }
        namespace = "com.svdatcore.datload.shared"
        minSdk = 26
    }
    sourceSets {
        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)

            api(project(":downloader:core"))
            api(project(":downloader:monitor"))

            api(project(":shared:config"))
            api(project(":shared:utils"))
            api(project(":shared:compose-utils"))
            api(project(":shared:resources"))
            api(project(":shared:auto-start"))
            api(project(":shared:updater"))

            api(libs.kotlin.coroutines.core)
            api(libs.kotlin.serialization.json)

            api(libs.decompose)
            api(libs.essenty.lifecycleCoroutines)
            api(libs.koin.core)

            api(libs.androidx.datastore)

            implementation(libs.okhttp.dnsoverhttps)
            implementation(libs.jsoup)

            implementation(libs.kotlinFileWatcher)

            //because we don't have material design, but we use ripple effect
            implementation(libs.compose.material.rippleEffect)

            api(libs.schemakt)

            // multiplatform scrollbars
            api(libs.fastscroller.core)
            api(libs.markdownRenderer.core)
            api(libs.compose.reorderable)
            api(libs.qrose.qr)
            api(project(":integration:core"))
            api(libs.uri.kmp)
        }
        androidMain {
            dependencies {
                api(libs.androidx.core.ktx)
                api(libs.androidx.activity.compose)
            }
        }
        val androidMain = getByName("androidMain")
        val desktopMain = getByName("desktopMain")
        desktopMain.dependencies {
            implementation(libs.nucleus.darkmodeDetector)
        }
        getByName("desktopTest") {
            dependencies {
                implementation(libs.kotest.runner)
                implementation(libs.kotest.assertions)
                implementation(libs.mockk)
                implementation(libs.kotlin.coroutines.test)
                implementation(libs.okhttp.mockwebserver)
            }
        }
    }
}

tasks.named<Test>("desktopTest") {
    useJUnitPlatform()
}


dependencies {
    add("kspAndroid", libs.arrow.opticKsp)
    add("kspDesktop", libs.arrow.opticKsp)
}

// generate a file with these constants
buildConfig {
    packageName = "com.svdatcore.datload.shared"
    buildConfigField(
        "PACKAGE_NAME",
        provider {
            getApplicationPackageName()
        }
    )
    buildConfigField(
        "APP_DISPLAY_NAME",
        provider { getPrettifiedAppName() }
    )
    buildConfigField(
        "DATA_DIR_NAME",
        provider { getAppDataDirName() }
    )
    buildConfigField(
        "APP_VERSION",
        provider { getAppVersionString() }
    )
    buildConfigField(
        "APP_NAME",
        provider { getAppName() }
    )
    buildConfigField(
        "DEEPLINK_SCHEME",
        provider { getAppDeeplinkSchema() }
    )
    buildConfigField(
        "PROJECT_WEBSITE",
        provider {
            "https://svdatcore.com"
        }
    )
    buildConfigField(
        "PROJECT_SOURCE_CODE",
        provider {
            "https://github.com/SV-DATCORE/datload"
        }
    )
    buildConfigField(
        "DONATE_LINK",
        provider {
            "https://svdatcore.com"
        }
    )
    buildConfigField(
        "PROJECT_GITHUB_OWNER",
        provider {
            "SV-DATCORE"
        }
    )
    buildConfigField(
        "PROJECT_GITHUB_REPO",
        provider {
            "datload"
        }
    )
    buildConfigField(
        "PROJECT_TRANSLATIONS",
        provider {
            "https://svdatcore.com"
        }
    )
    // pages of the browser extension in the stores, empty until it is published
    val extensionStores = BrowserExtensionStores(providers)
    buildConfigField(
        "INTEGRATION_CHROME_LINK",
        provider {
            extensionStores.chrome.publishedId.let { id ->
                if (id.isEmpty()) "" else "https://chromewebstore.google.com/detail/$id"
            }
        }
    )
    buildConfigField(
        "INTEGRATION_EDGE_LINK",
        provider {
            extensionStores.edge.publishedId.let { id ->
                if (id.isEmpty()) "" else "https://microsoftedge.microsoft.com/addons/detail/$id"
            }
        }
    )
    buildConfigField(
        "INTEGRATION_FIREFOX_LINK",
        provider {
            "https://svdatcore.com"
        }
    )
    buildConfigField(
        "INTEGRATION_FIREFOX_EXTENSION_ID",
        provider {
            "firefox-integration@svdatcore.com"
        }
    )
    // Extensions that may talk to the app (Chrome, Edge, Opera, Brave, Vivaldi): any other one is refused.
    // The first one is browser-extension/ installed by hand, see ExtensionIdentity.ts.
    // Chrome Web Store and Edge Add-ons give their own ids, they come from gradle.properties.
    buildConfigField(
        "INTEGRATION_CHROME_EXTENSION_ORIGINS",
        provider {
            listOf("chrome-extension://olldjghhmikjjinkpcfbdhfoneocclhh/") +
                    listOf(extensionStores.chrome.id, extensionStores.edge.id)
                        .filter { it.isNotEmpty() }
                        .map { "chrome-extension://$it/" }
        }
    )
    buildConfigField(
        "TELEGRAM_GROUP",
        provider {
            "https://svdatcore.com"
        }
    )
    buildConfigField(
        "TELEGRAM_CHANNEL",
        provider {
            "https://svdatcore.com"
        }
    )
}
