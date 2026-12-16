// Creates small videos with ffmpeg, so that no video has to be stored in the repository
import {execFile} from "node:child_process";
import {mkdir, readdir, readFile, writeFile} from "node:fs/promises";
import {join} from "node:path";
import {promisify} from "node:util";

const run = promisify(execFile)
export const VIDEO_SECONDS = 8

function encode(height, output, directory) {
    return run("ffmpeg", [
        "-v", "error", "-y",
        "-f", "lavfi", "-i", `testsrc2=size=${height * 16 / 9}x${height}:rate=25`,
        "-f", "lavfi", "-i", "sine=frequency=440",
        "-t", String(VIDEO_SECONDS), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-g", "50", "-c:a", "aac",
        ...output,
    ], {cwd: directory})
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
    // pieces of MP4, which need their initialization segment
    await mkdir(join(directory, "fmp4"), {recursive: true})
    await encode(360, [
        "-f", "hls", "-hls_time", "2", "-hls_playlist_type", "vod", "-hls_segment_type", "fmp4",
        "-hls_segment_filename", "part%d.m4s", "index.m3u8",
    ], join(directory, "fmp4"))
    // as when a website adds an advertisement: the app cannot put two initializations in one file
    const playlist = await readFile(join(directory, "fmp4", "index.m3u8"), "utf8")
    const lastSegment = playlist.lastIndexOf("#EXTINF")
    await writeFile(join(directory, "fmp4", "changing.m3u8"), [
        playlist.slice(0, lastSegment), '#EXT-X-DISCONTINUITY\n#EXT-X-MAP:URI="init.mp4?ad"\n', playlist.slice(lastSegment),
    ].join(""))
    // the picture and the sound in their own playlists
    await mkdir(join(directory, "split"), {recursive: true})
    await encode(360, [
        "-map", "0:v", "-map", "1:a", "-var_stream_map", "v:0,agroup:sound a:0,agroup:sound",
        "-f", "hls", "-hls_time", "2", "-hls_playlist_type", "vod", "-hls_segment_type", "fmp4",
        "-master_pl_name", "master.m3u8", "-hls_segment_filename", "part%v-%d.m4s", "index%v.m3u8",
    ], join(directory, "split"))
    const master = [
        "#EXTM3U",
        "#EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=640x360", "360/index.m3u8",
        "#EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1280x720", "720/index.m3u8", "",
    ].join("\n")
    await writeFile(join(directory, "master.m3u8"), master)
    // the same one, behind an address that does not say what it is
    await writeFile(join(directory, "playlist"), master)
    const segments = (await readdir(join(directory, "360"))).filter(name => name.endsWith(".ts"))
    const sizes = await Promise.all(segments.map(async name => (await readFile(join(directory, "360", name))).length))
    return {segmentCount: segments.length, size360: sizes.reduce((total, size) => total + size, 0)}
}
