import browser from "webextension-polyfill";
import {createIcon, IconName} from "~/overlay/OverlayIcons";
import {Position} from "~/overlay/OverlayPosition";
import {DownloadError, DownloadResult} from "~/overlay/OverlayProtocol";
import {QualityMenu} from "~/overlay/QualityMenu";
import {DownloadOption} from "~/overlay/VideoSource";

type Status = "ready" | "sending" | "sent" | "failed"

const SUCCESS_DURATION_MS = 3_000
// longer, because there is a sentence to read and something to do
const ERROR_DURATION_MS = 8_000
const SPACE_FOR_TRIGGER = 64
const MARGIN_ABOVE_TRIGGER = 16
// the title and two qualities
const COMFORTABLE_MENU_HEIGHT = 136
// in tiny players a cut menu is better than an invisible one
const MIN_MENU_HEIGHT = 60

const STATUS_ICONS: Record<Status, IconName> = {
    ready: "download", sending: "spinner", sent: "check", failed: "warning",
}
const ERROR_MESSAGES: Record<DownloadError, string> = {
    unreachable: "video_button_error_unreachable",
    rejected: "video_button_error_rejected",
    gone: "video_button_error_gone",
    reload: "video_button_error_reload",
}

/** The download button displayed on one video. */
export class VideoButton {
    readonly element = document.createElement("div")
    private readonly trigger = document.createElement("button")
    private readonly message = document.createElement("div")
    private readonly menu: QualityMenu
    private options: readonly DownloadOption[] = []
    private position: Position | null = null
    private status: Status = "ready"
    private resetTimer: ReturnType<typeof setTimeout> | undefined

    constructor(
        private readonly download: (option: DownloadOption) => Promise<DownloadResult>,
        // pages can create fake clicks, they must not start downloads
        private readonly isRealClick: (event: Event) => boolean = event => event.isTrusted,
    ) {
        this.menu = new QualityMenu(
            (option, event) => this.handleSelection(option, event),
            returnFocus => this.closeMenu(returnFocus),
        )
        this.trigger.type = "button"
        this.trigger.className = "trigger"
        this.trigger.addEventListener("click", event => this.handleClick(event))
        this.message.className = "message"
        // always in the page, otherwise screen readers do not announce its first text
        this.message.setAttribute("role", "status")
        const anchor = document.createElement("div")
        anchor.className = "anchor"
        anchor.append(this.trigger, this.menu.element, this.message)
        this.element.className = "video"
        this.element.append(anchor)
        this.render()
    }

    setOptions(options: readonly DownloadOption[]): void {
        if (JSON.stringify(options) === JSON.stringify(this.options)) {
            return
        }
        this.options = options
        if (!this.needsMenu) {
            this.closeMenu()
        }
        this.menu.setOptions(options)
        this.render()
    }

    /** Null hides the button. */
    moveTo(position: Position | null, viewportHeight: number): void {
        this.position = position
        if (position) {
            this.element.style.transform = `translate(${Math.round(position.x)}px, ${Math.round(position.y)}px)`
            const spaceBelow = viewportHeight - position.y - SPACE_FOR_TRIGGER
            const spaceAbove = position.y - MARGIN_ABOVE_TRIGGER
            const opensAbove = spaceBelow < COMFORTABLE_MENU_HEIGHT && spaceAbove > spaceBelow
            const menuHeight = Math.max(opensAbove ? spaceAbove : spaceBelow, MIN_MENU_HEIGHT)
            this.element.classList.toggle("menu-above", opensAbove)
            this.element.style.setProperty("--menu-height", `${Math.round(menuHeight)}px`)
        }
        this.updateVisibility()
    }

    setIdle(isIdle: boolean): void {
        this.element.classList.toggle("idle", isIdle && this.status === "ready" && !this.menu.isOpen)
    }

    closeMenu(returnFocus = false): void {
        if (!this.menu.isOpen) {
            return
        }
        this.menu.close()
        this.trigger.setAttribute("aria-expanded", "false")
        if (returnFocus) {
            this.trigger.focus()
        }
    }

    dispose(): void {
        clearTimeout(this.resetTimer)
        this.element.remove()
    }

    private get needsMenu(): boolean {
        return this.options.length > 1 || this.options.some(option => option.isSilent)
    }

    private handleClick(event: Event): void {
        if (!this.isRealClick(event) || this.status === "sending") {
            return
        }
        if (this.menu.isOpen) {
            this.closeMenu()
        } else if (this.needsMenu) {
            this.setStatus("ready")
            this.menu.open()
            this.trigger.setAttribute("aria-expanded", "true")
        } else if (this.options[0]) {
            void this.send(this.options[0])
        }
    }

    private handleSelection(option: DownloadOption, event: Event): void {
        if (this.isRealClick(event)) {
            this.closeMenu(true)
            void this.send(option)
        }
    }

    private async send(option: DownloadOption): Promise<void> {
        this.setStatus("sending", "video_button_sending")
        const result = await this.download(option)
        if (result.ok) {
            this.setStatus("sent", "video_button_sent", SUCCESS_DURATION_MS)
        } else {
            this.setStatus("failed", ERROR_MESSAGES[result.error], ERROR_DURATION_MS)
        }
    }

    private setStatus(status: Status, messageKey?: string, duration?: number): void {
        clearTimeout(this.resetTimer)
        this.status = status
        this.message.textContent = messageKey ? browser.i18n.getMessage(messageKey) : ""
        if (duration !== undefined) {
            this.resetTimer = setTimeout(() => this.setStatus("ready"), duration)
        }
        this.render()
    }

    private render(): void {
        const icons = [createIcon(STATUS_ICONS[this.status])]
        const label = browser.i18n.getMessage(this.needsMenu ? "video_button_choose" : "video_button_download")
        this.trigger.setAttribute("aria-label", label)
        this.trigger.title = label
        this.trigger.setAttribute("aria-disabled", String(this.status === "sending"))
        if (this.needsMenu) {
            icons.push(createIcon("chevron"))
            this.trigger.setAttribute("aria-haspopup", "menu")
            this.trigger.setAttribute("aria-expanded", String(this.menu.isOpen))
        } else {
            this.trigger.removeAttribute("aria-haspopup")
            this.trigger.removeAttribute("aria-expanded")
        }
        this.trigger.replaceChildren(...icons)
        this.updateVisibility()
    }

    private updateVisibility(): void {
        // a message stays readable even if the video changed while it was sent
        const hasContent = this.options.length > 0 || this.status !== "ready"
        this.element.hidden = this.position === null || !hasContent
    }
}
