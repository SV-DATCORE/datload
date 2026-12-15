// Creates small videos with ffmpeg, so that no video has to be stored in the repository
import {execFile} from "node:child_process";
import {mkdir, readdir, readFile, writeFile} from "node:fs/promises";
import {join} from "node:path";
import {promisify} from "node:util";

const run = promisify(execFile)
export const VIDEO_SECONDS = 8

function encode(height, output) {
    return run("ffmpeg", [
        "-v", "error", "-y",
        "-f", "lavfi", "-i", `testsrc2=size=${height * 16 / 9}x${height}:rate=25`,
        "-f", "lavfi", "-i", "sine=frequency=440",
        "-t", String(VIDEO_SECONDS), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-g", "50", "-c:a", "aac",
        ...output,
    ])
}

/** @param {string} directory */
export async function createMedia(directory) {
    for (const height of [360, 720]) {
        await mkdir(join(directory, `${height}`), {recursive: true})
        await encode(height, [
            "-f", "hls", "-hls_time", "2", "-hls_playlist_type", "vod",
            "-hls_segment_filename", join(directory, `${height}`, "part%d.ts"), join(directory, `${height}`, "index.m3u8"),
        ])
    }
    await encode(360, ["-movflags", "+faststart", join(directory, "film.mp4")])
    await writeFile(join(directory, "master.m3u8"), [
        "#EXTM3U",
        "#EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=640x360", "360/index.m3u8",
        "#EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1280x720", "720/index.m3u8", "",
    ].join("\n"))
    const segments = (await readdir(join(directory, "360"))).filter(name => name.endsWith(".ts"))
    const sizes = await Promise.all(segments.map(async name => (await readFile(join(directory, "360", name))).length))
    return {segmentCount: segments.length, size360: sizes.reduce((total, size) => total + size, 0)}
}
