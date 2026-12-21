const YOUTUBE_HOSTS = ["youtu.be", "youtube.com", "youtube-nocookie.com", "googlevideo.com"]

/** Match the destination host, including embeds, short links and the video CDN. */
export function isYouTubeUrl(url: string | null | undefined): boolean {
    if (!url || !URL.canParse(url)) return false
    const host = new URL(url).hostname.toLowerCase().replace(/\.+$/, "")
    return YOUTUBE_HOSTS.some(domain => host === domain || host.endsWith("." + domain))
}
