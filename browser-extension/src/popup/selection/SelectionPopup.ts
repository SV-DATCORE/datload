import { PositionInPage } from "~/utils/MouseUtil";
import browser from "webextension-polyfill";

const POPUP_CLASSNAME = "datload-selection-popup";
let showingPopup = false;

let onClickListener = () => {};

export function setOnPopupClicked(listener: () => void) {
    onClickListener = listener;
}

/** @param isRealClick pages can create fake clicks, they must not start downloads */
export function showAddDownloadPopupUi(
    position: PositionInPage,
    isRealClick: (event: Event) => boolean = event => event.isTrusted,
): void {
    if (showingPopup) {
        closeAddDownloadPopupUi();
    }
    createUi(
        position,
        isRealClick,
        () => {
            try {
                onClickListener();
            } finally {
                closeAddDownloadPopupUi();
            }
        },
        closeAddDownloadPopupUi
    );
    showingPopup = true;
}

export function closeAddDownloadPopupUi() {
    document.removeEventListener("mousedown", closeAddDownloadPopupUi);
    document.body.querySelectorAll(`.${POPUP_CLASSNAME}`).forEach((el) => {
        el.remove();
    });
    showingPopup = false;
}

function createUi(
    position: PositionInPage,
    isRealClick: (event: Event) => boolean,
    onAction: () => void,
    onCancel: () => void,
): void {
    const el = document.createElement("div");

    // Create shadow root
    const shadowRoot = el.attachShadow({ mode: "open" });
    const downloadSelectedText = browser.i18n.getMessage("selection_popup_download_selected");
    
    // Create style element using textContent to avoid CSP violation
    const styleEl = document.createElement("style");
    styleEl.textContent = `
    .datload {
        font-size: 12px;
        color: #FFFFFF;
        background: #1E1B3A;
        display: flex;
        align-items: stretch;
        flex-direction: row;
        cursor: pointer;
        border-radius: 999px;
        border: #AFA9EC solid 1px;
        overflow: hidden;
        user-select: none;
        box-shadow: rgba(0, 0, 0, 0.07) 0px 1px 2px, rgba(0, 0, 0, 0.07) 0px 2px 4px, rgba(0, 0, 0, 0.07) 0px 4px 8px, rgba(0, 0, 0, 0.07) 0px 8px 16px, rgba(0, 0, 0, 0.07) 0px 16px 32px, rgba(0, 0, 0, 0.07) 0px 32px 64px;
    }
    .datload * {
        transition: background-color ease 300ms;
    }
    .datload .download-btn .appIcon {
        width: 16px;
        height: 16px;
    }
    .datload .download-btn > * {
        padding-left: 4px;
        padding-right: 4px;
    }
    .datload .download-btn {
        display: flex;
        flex-shrink: 0;
        align-items: center;
        padding-left: 4px;
        padding-right: 8px;
        padding-top: 4px;
        padding-bottom: 4px;
    }
    .datload .download-btn:hover {
        background: rgba(255, 255, 255, 25%);
    }
    .datload .close-btn {
        background: rgba(255, 255, 255, 5%);
        padding-top: 4px;
        padding-bottom: 4px;
        padding-left: 4px;
        padding-right: 8px;
        display: flex;
        align-items: center;
        height: auto;
    }
    .datload .close-btn:hover {
        background: rgba(255, 255, 255, 25%);
    }
    `;
    shadowRoot.appendChild(styleEl);

    // Build popup DOM nodes directly to avoid innerHTML assignment.
    shadowRoot.appendChild(createPopupElement(downloadSelectedText));

    el.classList.add(POPUP_CLASSNAME);

    el.style.position = "absolute";
    document.body.append(el);

    const elWidth = el.getBoundingClientRect().width;
    const offsetX =
        position.x + elWidth >= window.innerWidth ? window.innerWidth - (elWidth + getScrollbarWidth()) : position.x;
    const offsetY = position.y;

    shadowRoot.querySelector(".download-btn")?.addEventListener("mousedown", (event) => {
        event.stopPropagation();
        if (isRealClick(event)) {
            onAction();
        }
    });

    shadowRoot.querySelector(".close-btn")?.addEventListener("mousedown", (event) => {
        event.stopPropagation();
        onCancel();
    });

    el.style.zIndex = "9999";
    el.style.top = offsetY + "px";
    el.style.left = offsetX + "px";
}

function createSvg(attributes: Record<string, string>, children: Array<{ tag: string; attrs: Record<string, string> }>): SVGSVGElement {
    const svgNs = "http://www.w3.org/2000/svg";
    const svg = document.createElementNS(svgNs, "svg");
    for (const [key, value] of Object.entries(attributes)) {
        svg.setAttribute(key, value);
    }
    for (const child of children) {
        const node = document.createElementNS(svgNs, child.tag);
        for (const [key, value] of Object.entries(child.attrs)) {
            node.setAttribute(key, value);
        }
        svg.appendChild(node);
    }
    return svg;
}

function createPopupElement(downloadSelectedText: string): HTMLDivElement {
    const root = document.createElement("div");
    root.dir = "ltr";
    root.className = "datload";

    const downloadBtn = document.createElement("div");
    downloadBtn.className = "download-btn";

    const appIcon = document.createElement("div");
    appIcon.className = "appIcon";
    appIcon.appendChild(createSvg(
        {width: "100%", height: "100%", viewBox: "0 0 64 64", fill: "none"},
        [
            {tag: "rect", attrs: {width: "64", height: "64", rx: "14", fill: "#3C3489"}},
            {
                tag: "path",
                attrs: {
                    d: "M17 13H29A19 19 0 0 1 29 51H17Z",
                    stroke: "#AFA9EC",
                    "stroke-width": "5",
                    "stroke-linejoin": "round",
                },
            },
            {
                tag: "path",
                attrs: {
                    d: "M30 21V40M23 33L30 40L37 33",
                    stroke: "#FFFFFF",
                    "stroke-width": "4.5",
                    "stroke-linecap": "round",
                    "stroke-linejoin": "round",
                },
            },
        ],
    ));

    const label = document.createElement("span");
    label.textContent = downloadSelectedText;
    downloadBtn.append(appIcon, label);

    const closeBtn = document.createElement("div");
    closeBtn.className = "close-btn";
    closeBtn.appendChild(createSvg(
        {width: "12", height: "12", viewBox: "0 0 24 24", fill: "none"},
        [
            {
                tag: "path",
                attrs: {
                    "fill-rule": "evenodd",
                    "clip-rule": "evenodd",
                    d: "M5.29289 5.29289C5.68342 4.90237 6.31658 4.90237 6.70711 5.29289L12 10.5858L17.2929 5.29289C17.6834 4.90237 18.3166 4.90237 18.7071 5.29289C19.0976 5.68342 19.0976 6.31658 18.7071 6.70711L13.4142 12L18.7071 17.2929C19.0976 17.6834 19.0976 18.3166 18.7071 18.7071C18.3166 19.0976 17.6834 19.0976 17.2929 18.7071L12 13.4142L6.70711 18.7071C6.31658 19.0976 5.68342 19.0976 5.29289 18.7071C4.90237 18.3166 4.90237 17.6834 5.29289 17.2929L10.5858 12L5.29289 6.70711C4.90237 6.31658 4.90237 5.68342 5.29289 5.29289Z",
                    fill: "currentColor",
                },
            },
        ],
    ));

    root.append(downloadBtn, closeBtn);
    return root;
}

function getScrollbarWidth() {
    return window.innerWidth - document.body.clientWidth;
}
