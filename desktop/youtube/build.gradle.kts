plugins {
    id(MyPlugins.kotlin)
    id(MyPlugins.composeDesktop)
    id(Plugins.Kotlin.serialization)
    alias(libs.plugins.kover)
}

dependencies {
    implementation(libs.kotlin.coroutines.core)
    implementation(libs.kotlin.serialization.json)
    implementation(libs.okhttp.okhttp)
    implementation(libs.okhttp.coroutines)
    implementation(libs.arrow.core)

    implementation(project(":downloader:core"))
    implementation(project(":downloader:monitor"))
    implementation(project(":shared:app"))
    implementation(project(":shared:utils"))
    implementation(project(":shared:resources"))
    implementation("com.svdatcore.core.util:platform:1")

    testImplementation(libs.kotest.runner)
    testImplementation(libs.kotest.assertions)
    testImplementation(libs.kotlin.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.mockk)
}

tasks.test {
    useJUnitPlatform()
    // opt-in: downloads a short public clip with the real tools, see YouTubeLiveTest
    listOf("datload.youtube.live", "datload.youtube.ytdlp").forEach { key ->
        providers.systemProperty(key).orNull?.let { systemProperty(key, it) }
    }
}
