package buildlogic

import org.gradle.api.artifacts.dsl.RepositoryHandler

/**
 * The torrent engine is only published with the releases of its project, Maven Central has old versions of it.
 * The fingerprints of its files are in gradle/verification-metadata.xml.
 */
fun RepositoryHandler.torrentEngineReleases() {
    ivy {
        setUrl("https://github.com/frostwire/frostwire-jlibtorrent/releases/download")
        patternLayout { artifact("release/[revision]/[module]-[revision].[ext]") }
        metadataSources { artifact() }
        content { includeGroup("com.frostwire") }
    }
}
