import browser from "webextension-polyfill";
import {DownloadOption} from "~/overlay/VideoSource";

/** List of qualities, usable with the mouse and with the keyboard. */
export class QualityMenu {
    readonly element = document.createElement("div")
    private items: HTMLButtonElement[] = []
    private options: readonly DownloadOption[] = []

    constructor(
        private readonly onSelect: (option: DownloadOption, event: Event) => void,
        private readonly onClose: (returnFocus: boolean) => void,
    ) {
        this.element.className = "menu"
        this.element.hidden = true
        this.element.setAttribute("role", "menu")
        this.element.setAttribute("aria-label", browser.i18n.getMessage("video_menu_title"))
        this.element.addEventListener("keydown", event => this.handleKey(event))
    }

    get isOpen(): boolean {
        return !this.element.hidden
    }

    setOptions(options: readonly DownloadOption[]): void {
        const focusedOption = this.options[this.items.findIndex(item => this.hasFocus(item))]
        const title = createText("div", "menu-title", browser.i18n.getMessage("video_menu_title"))
        title.setAttribute("aria-hidden", "true")
        this.options = options
        this.items = options.map(option => this.createItem(option))
        this.element.replaceChildren(title, ...this.items)
        if (focusedOption) {
            // the names of the qualities can arrive while the menu is open, and change the order
            const index = options.findIndex(option => isSameTarget(option, focusedOption))
            this.items[Math.max(index, 0)]?.focus()
        }
    }

    open(): void {
        this.element.hidden = false
        this.items[0]?.focus()
    }

    close(): void {
        this.element.hidden = true
    }

    private hasFocus(item: HTMLButtonElement): boolean {
        const root = item.getRootNode()
        return (root instanceof ShadowRoot || root instanceof Document) && root.activeElement === item
    }

    private createItem(option: DownloadOption): HTMLButtonElement {
        const item = document.createElement("button")
        item.type = "button"
        item.className = "menu-item"
        item.tabIndex = -1
        item.setAttribute("role", "menuitem")
        const fallbackTitle = option.kind === "file" ? "video_menu_file" : "video_menu_stream"
        const details = option.isSilent
            ? [browser.i18n.getMessage("video_menu_no_sound"), ...option.details]
            : option.details
        item.append(
            createText("span", "menu-name", option.title ?? browser.i18n.getMessage(fallbackTitle)),
            createText("span", "menu-details", details.join(" · ")),
        )
        item.addEventListener("click", event => this.onSelect(option, event))
        return item
    }

    private handleKey(event: KeyboardEvent): void {
        const current = this.items.indexOf(event.target as HTMLButtonElement)
        const last = this.items.length - 1
        const targets: Record<string, number> = {
            ArrowDown: current === last ? 0 : current + 1,
            ArrowUp: current <= 0 ? last : current - 1,
            Home: 0,
            End: last,
        }
        if (event.key === "Escape" || event.key === "Tab") {
            this.onClose(event.key === "Escape")
        } else if (event.key in targets) {
            event.preventDefault()
            this.items[targets[event.key]].focus()
        }
    }
}

function isSameTarget(a: DownloadOption, b: DownloadOption): boolean {
    return JSON.stringify(a.target) === JSON.stringify(b.target)
}

function createText(tag: "div" | "span", className: string, text: string): HTMLElement {
    const element = document.createElement(tag)
    element.className = className
    element.textContent = text
    return element
}
