import {OverlayClient} from "~/overlay/OverlayClient";
import {createOverlayHost} from "~/overlay/OverlayHost";
import {VideoOverlay} from "~/overlay/VideoOverlay";

// images and other files opened directly in a tab are not HTML pages
if (document.documentElement instanceof HTMLElement) {
    new VideoOverlay(new OverlayClient(), createOverlayHost()).start()
}
