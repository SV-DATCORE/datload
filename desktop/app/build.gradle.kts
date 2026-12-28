import buildlogic.BrowserExtensionStores
import buildlogic.CiUtils
import buildlogic.versioning.*
import com.mikepenz.aboutlibraries.plugin.DuplicateMode
import com.mikepenz.aboutlibraries.plugin.DuplicateRule
import dev.nucleusframework.desktop.application.dsl.TargetFormat
import com.svdatcore.core.util.platform.Arch
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isLinux
import com.svdatcore.core.util.platform.isMac
import com.svdatcore.core.util.platform.isWindows

plugins {
    id(MyPlugins.kotlin)
    id(MyPlugins.composeDesktop)
    id(Plugins.Kotlin.serialization)
    id(Plugins.ksp)
    id(Plugins.aboutLibraries)
    id(Plugins.kotlinRpc)
    id("com.svdatcore.core.installer-plugin")
}


dependencies {
    implementation(libs.decompose)
    implementation(libs.decompose.jbCompose)

    implementation(libs.koin.core)

    implementation(libs.kotlin.serialization.json)

    implementation(libs.kotlin.coroutines.core)
    implementation(libs.kotlin.coroutines.swing)

    implementation(libs.kotlin.datetime)

    implementation(libs.compose.reorderable)

    implementation(libs.arrow.core)
    implementation(libs.arrow.optics)
    ksp(libs.arrow.opticKsp)

    implementation(libs.androidx.datastore)

    implementation(libs.aboutLibraries.core)
    implementation(libs.markdownRenderer.core)
    implementation(libs.filekit.dialogs.compose) {
        exclude(group = "net.java.dev.jna")
        exclude(group = "com.github.hypfvieh", module = "dbus-java-transport-native-unixsocket")
    }
    implementation(libs.proxyVole) {
        exclude(group = "net.java.dev.jna")
    }
    implementation(libs.jna.core)
    implementation(libs.jna.platform)

    implementation(libs.kotlin.reflect) // used by kotlin-rpc
    implementation(libs.kotlinx.rpc.client)
    implementation(libs.kotlinx.rpc.client.ktor)
    implementation(libs.kotlinx.rpc.server)
    implementation(libs.kotlinx.rpc.server.ktor)
    implementation(libs.kotlinx.rpc.serializationJson)

    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.server.cio)

    // cli
    implementation(libs.clikit)

    implementation(project(":downloader:core"))
    implementation(project(":downloader:monitor"))

    implementation(project(":integration:server"))
    implementation(project(":desktop:shared"))
    implementation(project(":desktop:youtube"))
    implementation(project(":desktop:app-utils"))

    implementation(libs.composeNativeTray)
    implementation(libs.nucleus.aot)

    implementation(project(":shared:app"))
    implementation(project(":shared:utils"))
    implementation(project(":shared:torrent"))
    implementation(project(":shared:updater"))
    implementation(project(":desktop:mac_utils"))
    implementation(project(":desktop:slf4j-impl"))

    testImplementation(libs.kotest.runner)
    testImplementation(libs.kotest.assertions)
    testImplementation(libs.okhttp.okhttp)
}

tasks.test {
    useJUnitPlatform()
}

aboutLibraries {
    collect {
        // the torrent engine does not come from a Maven repository, so its licences are written by hand
        configPath = rootProject.layout.projectDirectory.dir("config/aboutlibraries")
    }
    export {
        prettyPrint = true
    }
    library {
        mergePlatformArtifacts = true
        duplicationMode = DuplicateMode.MERGE
        duplicationRule = DuplicateRule.SIMPLE
    }
}

val isAOTEnabled = false

// ======= the browser extension comes with the app, see BrowserExtensionFiles.kt
val extensionStores = BrowserExtensionStores(providers)
val browserExtensionDir: Directory = rootProject.layout.projectDirectory.dir("browser-extension")
val npmExecutable = if (Platform.isWindows()) "npm.cmd" else "npm"

val installBrowserExtensionDependencies = tasks.register<Exec>("installBrowserExtensionDependencies") {
    val wantedDependencies = browserExtensionDir.file("package-lock.json").asFile
    // npm writes it at the end of an installation
    val installedDependencies = browserExtensionDir.file("node_modules/.package-lock.json").asFile
    onlyIf("the dependencies are not up to date") {
        installedDependencies.lastModified() < wantedDependencies.lastModified()
    }
    workingDir(browserExtensionDir)
    commandLine(npmExecutable, "ci")
}
val buildBrowserExtension = tasks.register<Exec>("buildBrowserExtension") {
    description = "Builds the extension for Chrome, Edge, Opera, Brave and Vivaldi"
    dependsOn(installBrowserExtensionDependencies)
    // not browser-extension/dist: developers load the extension from there
    val output = layout.buildDirectory.dir("browser-extension/unpacked")
    inputs.files(
        browserExtensionDir.asFileTree.matching {
            include(
                "src/**", "public/**", "scripts/buildId.ts", "LICENSE", "NOTICE",
                "package.json", "package-lock.json", "tsconfig.json", "*.config.ts", "*.config.js",
            )
        }
    ).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(output)
    workingDir(browserExtensionDir)
    environment("EXTENSION_OUT_DIR", output.get().asFile.absolutePath)
    commandLine(npmExecutable, "run", "build:chrome")
}
val packBrowserExtension = tasks.register<Zip>("packBrowserExtension") {
    from(buildBrowserExtension)
    destinationDirectory.set(layout.buildDirectory.dir("browser-extension"))
    archiveFileName.set("browser-extension.zip")
}

tasks.processResources {
    from(tasks.named("exportLibraryDefinitions"))
    from(packBrowserExtension) {
        into("browser-extension")
    }
}

val cliBinaryName = "${getAppName()}Cli"
val nativeMessagingHostBinaryName = "${getAppName()}NativeMessagingHost"

val desktopPackageName = "com.svdatcore.datload.desktop"
nucleus {
    application {
        buildTypes.release.proguard {
            isEnabled.set(false)
        }

        // Define the main class for the application.
        mainClass = "$desktopPackageName.AppKt"
        additionalLaunchers {
            create(cliBinaryName) {
                mainClass = "$desktopPackageName.cli.CliAppKt"
                winConsole = true
                jvmArgs(*defaultJvmArgs())
            }
            create(nativeMessagingHostBinaryName) {
                mainClass = "$desktopPackageName.nativemessaging.host.NativeMessagingHostKt"
                winConsole = true
                jvmArgs(
                    *defaultJvmArgs(),
                    // we don't want to write anything other than browser's stdio!
                    "-Xlog:disable"
                )
            }
        }
        nativeDistributions {
            cleanupNativeLibs = true
            aotCache {
                enabled = isAOTEnabled
            }
            modules(
                "java.instrument",
                "jdk.unsupported",
                "jdk.accessibility",
            )
            if (Platform.isLinux()) {
                // filekit library requires this module in linux.
                modules("jdk.security.auth")
            }
            packageVersion = getAppVersionStringForPackaging()
            packageName = getAppName()
            vendor = "SV DATCORE"
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            val menuGroupName = getPrettifiedAppName()
            licenseFile.set(rootProject.file("LICENSE"))
            linux {
                appCategory = "Network"
                iconFile = project.file("icons/icon.png")
                menuGroup = menuGroupName
                shortcut = true
                if (Platform.isLinux()) {
                    jvmArgs("--add-opens=java.base/java.io=ALL-UNNAMED")
                }
            }
            macOS {
                iconFile = project.file("icons/icon.icns")
                infoPlist {
                    extraKeysRawXml = """
                            <key>LSUIElement</key>
                            <string>true</string>
                        """.trimIndent()
                }
                if (Platform.isMac()) {
                    jvmArgs("-Dapple.awt.enableTemplateImages=true")
                }
            }
            windows {
                upgradeUuid = providers.gradleProperty("INSTALLER.WINDOWS.UPGRADE_UUID").orNull
                iconFile = project.file("icons/icon.ico")
                console = false
                dirChooser = true
                shortcut = true
                menuGroup = menuGroupName
                menu = true
            }
        }
    }
}

/** An app folder that is already built and signed, see scripts/windows/sign-release.ps1 */
val signedWindowsAppImage = providers.gradleProperty("datload.windowsAppImage").orNull?.let(::File)

installerPlugin {
    if (signedWindowsAppImage == null) {
        dependsOn("createReleaseDistributable")
    }
    outputFolder.set(
        layout.buildDirectory.dir(if (signedWindowsAppImage == null) "custom-installer" else "signed-installer")
    )
    windows {
        appName = getAppName()
        appDisplayName = getPrettifiedAppName()
        appVersion = getAppVersionStringForPackaging(TargetFormat.Exe)
        appDisplayVersion = getAppVersionString()
        appDataDirName = getAppDataDirName()
        inputDir = signedWindowsAppImage
            ?: project.file("build/compose/binaries/main-release/app/${getAppName()}")
        outputFileName = getAppName()
        licenceFile = rootProject.file("LICENSE")
        iconFile = project.file("icons/icon.ico")
        nsisTemplate = project.file("resources/installer/nsis-script-template.nsi")
        extraParams = mapOf(
            "deeplink_scheme" to getAppDeeplinkSchema(),
            "native_messaging_host_binary_name" to nativeMessagingHostBinaryName,
            "cli_binary_name" to cliBinaryName,
            "app_publisher" to "SV DATCORE",
            "app_package_name" to getApplicationPackageName(),
            "app_version_with_build" to "${getAppVersionStringForPackaging(TargetFormat.Exe)}.0",
            "source_code_url" to "https://github.com/SV-DATCORE/datload",
            "project_website" to "svdatcore.com",
            "chrome_store_id" to extensionStores.chrome.publishedId,
            "edge_store_id" to extensionStores.edge.publishedId,
            "copyright" to "© 2026 SV DATCORE",
            // empty when nothing has to be signed
            "sign_command" to providers.environmentVariable("DATLOAD_SIGN_COMMAND").getOrElse(""),
            "header_image_file" to project.file("resources/installer/datload-header-image.bmp"),
            "sidebar_image_file" to project.file("resources/installer/datload-sidebar-image.bmp")
        )
    }
    macos {
        appName = getAppName()
        inputDir = project.file("build/compose/binaries/main-release/app/")
        appFileName = "${getAppName()}.app"
        backgroundImage = project.file("resources/installer/dmg_background.png")
        outputFileName = getAppName()
        licenseFile = rootProject.file("LICENSE")
        volumeIcon = project.file("icons/icon.icns")
    }
}

/**
 * Temporary workaround. needs to be improved by the plugin.
 * I want to add default jvm-args used by the default launcher.
 * however when I add a single item to the jvmArgs, all default values are gone!
 * so I have to manually add these default values to each additional launcher
 */
fun defaultJvmArgs(): Array<String> {
    fun appDir(vararg pathParts: String): String {
        /** For windows we need to pass '\\' to jpackage file, each '\' need to be escaped.
        Otherwise '$APPDIR\resources' is passed to jpackage,
        and '\r' is treated as a special character at run time.
         */
        val separator = if (Platform.isWindows()) "\\\\" else "/"
        return listOf($$"$APPDIR", *pathParts).joinToString(separator) { it }
    }

    return buildList {
        if (isAOTEnabled) {
            add("-XX:AOTCache=${appDir("app.aot")}")
        }
        add("-Dcompose.application.resources.dir=${appDir("resources")}")
        add("-Dcompose.application.configure.swing.globals=true")
        add("--enable-native-access=ALL-UNNAMED")
        add("-Dnucleus.executable.type=dev")
        add("-Dnucleus.app.id=${getAppName()}")
        if (Platform.isMac()) {
            add("-Dapple.awt.enableTemplateImages=true")
        }
        add("-Dskiko.library.path=${appDir()}")
    }.toTypedArray()
}

fun Task.dependsOnAOT() {
    if (isAOTEnabled) {
        dependsOn("generateReleaseAotCache")
    }
}

val postReleaseDistributable = tasks.register("postReleaseDistributable") {
    dependsOn("createReleaseDistributable")
    description = "Any modification need to be added to the app distributable folder, should be added here"
    dependsOnAOT()
}
if (signedWindowsAppImage == null) {
    installerPlugin.dependsOn(postReleaseDistributable)
}

// ======= begin of GitHub action stuff
val ciDir = CiUtils.getCiDir(project)

val appPackageNameByComposePlugin
    get() = requireNotNull(nucleus.application.nativeDistributions.packageName) {
        "compose.desktop.application.nativeDistributions.packageName must not be null!"
    }

val distributableAppArchiveDir: Provider<Directory> =
    project.layout.buildDirectory.dir("dist/archives")

fun AbstractArchiveTask.fromAppImagePath() {
    from(tasks.named("createReleaseDistributable"))
    destinationDirectory.set(distributableAppArchiveDir)
}

/**
 * gradle 9 removes file permissions and timestamp by default in archive tasks!. but we want them!
 */
fun AbstractArchiveTask.preserveFileAttributes() {
    // Make file order based on the file system
    isReproducibleFileOrder = false
    // Use file timestamps from the file system
    isPreserveFileTimestamps = true
    // Use permissions from the file system
    useFileSystemPermissions()
}

val createDistributableAppArchiveTar = tasks.register("createDistributableAppArchiveTar", Tar::class) {
    dependsOn(postReleaseDistributable)
    preserveFileAttributes()
    archiveFileName.set("app.tar.gz")
    compression = Compression.GZIP
    fromAppImagePath()
}
val createDistributableAppArchiveZip = tasks.register("createDistributableAppArchiveZip", Zip::class) {
    dependsOn(postReleaseDistributable)
    preserveFileAttributes()
    archiveFileName.set("app.zip")
    fromAppImagePath()
}
val createDistributableAppArchive = tasks.register("createDistributableAppArchive") {
    when (Platform.getCurrentPlatform()) {
        Platform.Desktop.Linux,
        Platform.Desktop.MacOS -> dependsOn(createDistributableAppArchiveTar)

        Platform.Desktop.Windows -> dependsOn(createDistributableAppArchiveZip)
        Platform.Android -> error("this task is used for desktop only")
    }
}

tasks.register(CiUtils.getCreateBinaryFolderForCiTaskName()) {
    if (installerPlugin.isThisPlatformSupported()) {
        dependsOn(installerPlugin.createInstallerTask)
        inputs.dir(installerPlugin.outputFolder)
    }
    dependsOn(createDistributableAppArchive)
    inputs.property("appVersion", getAppVersionString())
    inputs.dir(distributableAppArchiveDir)
    outputs.dir(ciDir.binariesDir)
    doLast {
        val output = ciDir.binariesDir.get().asFile
        val packageName = appPackageNameByComposePlugin

        if (installerPlugin.isThisPlatformSupported()) {
            val targets = installerPlugin.getCreatedInstallerTargetFormats()
            for (target in targets) {
                CiUtils.movePackagedAndCreateSignature(
                    appVersion = getAppVersion(),
                    packageName = packageName,
                    target = target,
                    basePackagedAppsDir = installerPlugin.outputFolder.get().asFile,
                    outputDir = output,
                )
            }
            logger.lifecycle("app packages for '${targets.joinToString(", ") { it.name }}' written in $output using the installer plugin")
        }
        val appArchiveDistributableDir = distributableAppArchiveDir.get().asFile
        CiUtils.copyAndHashToDestination(
            distributableAppArchiveDir.get().asFile.resolve(
                CiUtils.getFileOfDistributedArchivedTarget(
                    appArchiveDistributableDir,
                )
            ),
            output,
            CiUtils.getTargetFileName(
                packageName,
                getAppVersion(),
                null, // this is not an installer (it will be automatically converted to current os name
                Arch.getCurrentArch().name
            )
        )
        logger.lifecycle("distributable app archive written in ${output}")
    }
}
// ======= end of GitHub action stuff
