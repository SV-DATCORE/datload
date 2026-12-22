const hlsPlayer = master => `<video id="player" muted autoplay></video><script src="/hls.js"></script><script>
    const hls = new Hls({startLevel: 0, xhrSetup: request => { request.withCredentials = true }})
    hls.loadSource("${master}")
    hls.attachMedia(document.getElementById("player"))
</script>`

/** Pages of the test website, by path. */
export function createPages({cdn, embed}) {
    return {
        "/links": '<p>Start <a href="https://youtu.be/Datload0001">video</a> <a href="/book.zip">book</a> end</p>',
        "/capture": '<a href="/book.zip">Download</a>',
        "/file": `<video src="${cdn}/film.mp4" controls muted></video>`,
        "/two": `<video src="${cdn}/film.mp4" muted></video><video src="${cdn}/film.mp4?2" muted></video>`,
        "/stream": hlsPlayer(`${cdn}/master.m3u8`),
        // Firefox has something of its own with the name of this frame, and the extension uses it
        "/unnamed-stream": `${hlsPlayer(`${cdn}/playlist?id=1`)}<iframe name="content" src="${embed}/empty"></iframe>`,
        "/fmp4-stream": hlsPlayer(`${cdn}/fmp4/index.m3u8`),
        "/split-stream": hlsPlayer(`${cdn}/split/master.m3u8`),
        "/changing-stream": hlsPlayer(`${cdn}/fmp4/changing.m3u8`),
        "/empty-player": `<video muted></video>`,
        "/camera": `<canvas id="image"></canvas><video id="player" muted autoplay></video><script>
            const image = document.getElementById("image")
            image.getContext("2d").fillRect(0, 0, 100, 100)
            document.getElementById("player").srcObject = image.captureStream()
        </script>`,
        "/native-stream": `<video src="${cdn}/master.m3u8" muted autoplay></video>`,
        "/embedded": `<iframe src="${embed}/file"></iframe>`,
        "/sandboxed": `<iframe sandbox="allow-scripts" src="${embed}/stream"></iframe>`,
        "/blank-frame": `<iframe id="frame"></iframe><script>
            document.getElementById("frame").contentDocument.body.innerHTML = '<video src="${cdn}/film.mp4" muted width="600" height="330"></video>'
        </script>`,
        "/component": `<my-player style="display:inline-block"></my-player><script>setTimeout(() => {
            const root = document.querySelector("my-player").attachShadow({mode: "closed"})
            root.innerHTML = '<style>video{width:640px;height:360px}</style><video src="${cdn}/film.mp4" muted></video>'
        }, 800)</script>`,
        "/hostile": `<style>* {display:none !important; opacity:0 !important} html,body,video{display:block !important;opacity:1 !important}</style>
            <video src="${cdn}/film.mp4" muted></video><script>
            window.pageClicks = 0
            document.addEventListener("click", () => window.pageClicks++, true)
            setInterval(() => document.querySelector("datload-video-overlay")?.shadowRoot?.querySelector("button")?.click(), 100)
        </script>`,
        "/empty": `<p>Pas de vidéo ici</p>`,
    }
}
