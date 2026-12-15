plugins {
    `kotlin-dsl`
}
repositories {
    mavenCentral()
}
version = 1
group = "com.svdatcore.core.plugin"
dependencies {
    implementation("com.svdatcore.core.util:platform:1")
    implementation(libs.handlebarsJava)
}
gradlePlugin {
    plugins {
        create("installer-plugin") {
            id = "com.svdatcore.core.installer-plugin"
            implementationClass = "com.svdatcore.core.installer.InstallerPlugin"
        }
    }
}
