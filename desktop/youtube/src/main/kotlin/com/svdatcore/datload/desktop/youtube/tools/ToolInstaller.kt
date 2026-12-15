package com.svdatcore.datload.desktop.youtube.tools

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.coroutines.executeAsync
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

data class InstalledTool(
    val version: String,
    val executable: File,
    val checkedAt: Long,
)

interface ToolInstallation {
    fun find(toolPackage: ToolPackage): InstalledTool?
    suspend fun install(toolPackage: ToolPackage, onProgress: (received: Long, total: Long) -> Unit): InstalledTool
    suspend fun updateIfNeeded(toolPackage: ToolPackage): InstalledTool?
}

/**
 * Downloads the official tools into the application's folder.
 * A file is only kept, and so only run, when its SHA-256 is the one GitHub announces.
 *
 * Each version lives in a folder named after its checksum: the running one is never overwritten.
 */
class ToolInstaller(
    private val client: OkHttpClient,
    private val folder: File,
    endpoints: GithubEndpoints = GithubEndpoints(),
    private val now: () -> Long = System::currentTimeMillis,
) : ToolInstallation {
    private val releases = GithubReleases(client, endpoints)
    private val folderName = Regex("[0-9a-f]{16}")

    override fun find(toolPackage: ToolPackage): InstalledTool? {
        val record = readRecord(toolPackage) ?: return null
        val executable = toolFolder(toolPackage).resolve(record.folder).resolve(toolPackage.executableName)
        if (!executable.isFile) return null
        return InstalledTool(record.version, executable, record.checkedAt)
    }

    override suspend fun install(
        toolPackage: ToolPackage,
        onProgress: (received: Long, total: Long) -> Unit,
    ): InstalledTool {
        return install(toolPackage, releases.latest(toolPackage), onProgress)
    }

    override suspend fun updateIfNeeded(toolPackage: ToolPackage): InstalledTool? {
        val current = find(toolPackage) ?: return null
        val asset = releases.latest(toolPackage)
        if (current.executable.parentFile.name == asset.folderName()) {
            return withContext(Dispatchers.IO) { remember(toolPackage, asset) }
        }
        return install(toolPackage, asset) { _, _ -> }
    }

    private suspend fun install(
        toolPackage: ToolPackage,
        asset: ReleaseAsset,
        onProgress: (received: Long, total: Long) -> Unit,
    ): InstalledTool = withContext(Dispatchers.IO) {
        val toolFolder = toolFolder(toolPackage).apply { mkdirs() }
        val staging = Files.createTempDirectory(toolFolder.toPath(), STAGING_PREFIX).toFile()
        try {
            val download = staging.resolve("download")
            download(asset, download, onProgress)
            val content = staging.resolve("content").apply { mkdirs() }
            unpack(toolPackage, download, content)
            val destination = toolFolder.resolve(asset.folderName())
            destination.deleteRecursively()
            Files.move(content.toPath(), destination.toPath())
        } finally {
            staging.deleteRecursively()
            if (toolFolder.list().isNullOrEmpty()) toolFolder.delete()
        }
        remember(toolPackage, asset).also { removeOtherVersions(toolFolder, keep = asset.folderName()) }
    }

    private suspend fun download(
        asset: ReleaseAsset,
        destination: File,
        onProgress: (received: Long, total: Long) -> Unit,
    ) {
        val digest = MessageDigest.getInstance("SHA-256")
        var received = 0L
        client.newCall(Request.Builder().url(asset.link).build()).executeAsync().use { response ->
            if (!response.isSuccessful) throw IOException("The server answered ${response.code} for ${asset.link}")
            withContext(Dispatchers.IO) {
                destination.outputStream().use { output ->
                    val input = response.body.byteStream()
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        received += count
                        if (received > asset.sizeBytes) throw IOException("The file is bigger than announced")
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        onProgress(received, asset.sizeBytes)
                    }
                }
            }
        }
        val actual = digest.digest().toHexString()
        if (actual != asset.sha256) {
            throw IOException("The checksum of ${asset.link.substringAfterLast('/')} is wrong, the file was deleted")
        }
    }

    private fun unpack(toolPackage: ToolPackage, download: File, destination: File) {
        if (toolPackage.archiveFolder == null) {
            Files.move(
                download.toPath(),
                destination.resolve(toolPackage.executableName).toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        } else {
            ToolArchive.extract(download, toolPackage.archiveFolder, destination)
        }
        val executable = destination.resolve(toolPackage.executableName)
        if (!executable.isFile) throw IOException("${toolPackage.executableName} is missing from ${toolPackage.assetName}")
        destination.listFiles().orEmpty().forEach { it.setExecutable(true) }
    }

    private fun remember(toolPackage: ToolPackage, asset: ReleaseAsset): InstalledTool {
        val record = Record(version = asset.version, folder = asset.folderName(), checkedAt = now())
        val temporary = toolFolder(toolPackage).resolve("$RECORD_FILE.new")
        temporary.writeText(Json.encodeToString(Record.serializer(), record))
        Files.move(temporary.toPath(), recordFile(toolPackage).toPath(), StandardCopyOption.REPLACE_EXISTING)
        return checkNotNull(find(toolPackage)) { "${toolPackage.executableName} disappeared during its installation" }
    }

    private fun readRecord(toolPackage: ToolPackage): Record? {
        val file = recordFile(toolPackage)
        if (!file.isFile) return null
        return try {
            Json.decodeFromString(Record.serializer(), file.readText()).takeIf { folderName.matches(it.folder) }
        } catch (_: SerializationException) {
            null // the tool will simply be installed again
        }
    }

    /**
     * best effort: Windows refuses to delete a program that is still running, it will go with the next update
     */
    private fun removeOtherVersions(toolFolder: File, keep: String) {
        toolFolder.listFiles { file -> file.isDirectory && file.name != keep }?.forEach { it.deleteRecursively() }
    }

    private fun ReleaseAsset.folderName() = sha256.take(16)
    private fun toolFolder(toolPackage: ToolPackage) = folder.resolve(toolPackage.tool.name.lowercase())
    private fun recordFile(toolPackage: ToolPackage) = toolFolder(toolPackage).resolve(RECORD_FILE)

    @Serializable
    private data class Record(val version: String, val folder: String, val checkedAt: Long)

    private companion object {
        const val RECORD_FILE = "installed.json"
        const val STAGING_PREFIX = "installing-"
        const val BUFFER_SIZE = 64 * 1024
    }
}
