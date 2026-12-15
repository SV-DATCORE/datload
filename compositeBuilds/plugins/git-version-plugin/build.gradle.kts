plugins {
    `kotlin-dsl`
}
repositories {
    mavenCentral()
}
version = 1
group = "com.svdatcore.core.plugin"
dependencies {
    implementation(libs.semver)
    implementation(libs.jgit)
}
gradlePlugin {
    plugins {
        create("git-version-plugin") {
            id = "com.svdatcore.core.git-version-plugin"
            implementationClass = "com.svdatcore.core.git_version.GitVersionPlugin"
        }
    }
}