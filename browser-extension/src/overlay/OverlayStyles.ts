export const OVERLAY_STYLES = `
:host {
    --surface: #3C3489;
    --surface-hover: #4F45AE;
    --menu: #1E1B3A;
    --accent: #AFA9EC;
    --text: #FFFFFF;
    --text-secondary: #CFCBF7;
}
.video {
    position: absolute;
    top: 0;
    left: 0;
    width: 0;
    font: 500 14px/1.4 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
    color: var(--text);
}
.video[hidden], .menu[hidden] { display: none; }
.anchor {
    position: absolute;
    top: 0;
    right: 0;
    display: flex;
    flex-direction: column;
    align-items: flex-end;
    gap: 8px;
}
button {
    font: inherit;
    color: inherit;
    margin: 0;
    cursor: pointer;
    touch-action: manipulation;
}
button:focus-visible {
    outline: 3px solid #FFFFFF;
    outline-offset: 2px;
    box-shadow: 0 0 0 7px #1E1B3A;
}
.trigger {
    pointer-events: auto;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-width: 44px;
    height: 44px;
    padding: 0 10px;
    border: 1px solid var(--accent);
    border-radius: 12px;
    background: var(--surface);
    box-shadow: 0 2px 10px rgba(0, 0, 0, .45);
    transition: opacity 200ms ease-out, background-color 150ms ease-out;
}
.trigger:hover { background: var(--surface-hover); }
.trigger:active { transform: scale(.96); }
.video.unavailable .trigger { border-color: var(--text-secondary); background: var(--menu); color: var(--text-secondary); }
.video.unavailable .trigger:hover { color: var(--text); }
.trigger[aria-disabled="true"] { cursor: progress; }
.video.idle .trigger:not(:hover):not(:focus-visible) { opacity: .5; }
.icon {
    width: 22px;
    height: 22px;
    flex: none;
    fill: none;
    stroke: currentColor;
    stroke-width: 2.4;
    stroke-linecap: round;
    stroke-linejoin: round;
}
.icon-chevron { width: 16px; height: 16px; margin-inline-start: 4px; }
.icon-spinner { animation: turn 900ms linear infinite; }
@keyframes turn { to { transform: rotate(360deg); } }
.menu, .message {
    pointer-events: auto;
    box-sizing: border-box;
    border: 1px solid var(--accent);
    border-radius: 12px;
    background: var(--menu);
    box-shadow: 0 6px 24px rgba(0, 0, 0, .5);
}
.menu {
    width: max-content;
    min-width: 200px;
    max-width: 320px;
    max-height: var(--menu-height, 60vh);
    overflow-y: auto;
    padding: 6px;
}
.menu-above .menu { position: absolute; right: 0; bottom: calc(100% + 8px); }
.menu-title { padding: 6px 10px; color: var(--text-secondary); }
.menu-item {
    display: flex;
    width: 100%;
    min-height: 44px;
    align-items: center;
    justify-content: space-between;
    gap: 16px;
    padding: 6px 10px;
    border: 0;
    border-radius: 8px;
    background: transparent;
    text-align: start;
}
.menu-item:hover, .menu-item:focus { background: var(--surface); }
.menu-item:focus-visible { outline-offset: -3px; box-shadow: none; }
.menu-details { color: var(--text-secondary); font-variant-numeric: tabular-nums; }
.message { width: max-content; max-width: 280px; padding: 10px 12px; }
.message:empty { position: absolute; width: 1px; padding: 0; border: 0; box-shadow: none; opacity: 0; pointer-events: none; }
@media (prefers-reduced-motion: reduce) {
    .trigger { transition: none; }
    .trigger:active { transform: none; }
    .icon-spinner { animation-duration: 3s; }
}
@media (forced-colors: active) {
    .trigger, .menu, .message { border-color: ButtonText; }
}
`
