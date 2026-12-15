import {vi} from "vitest";

type Listener = (...args: any[]) => unknown

function createEvent() {
    const listeners = new Set<Listener>()
    return {
        addListener: (listener: Listener) => void listeners.add(listener),
        removeListener: (listener: Listener) => void listeners.delete(listener),
        emit: (...args: unknown[]) => [...listeners].map(listener => listener(...args)),
        clear: () => listeners.clear(),
    }
}

/** The parts of the WebExtension API used by the code under test. */
export const fakeBrowser = {
    i18n: {
        getMessage: (key: string) => key,
    },
    runtime: {
        id: "test-extension" as string | undefined,
        onMessage: createEvent(),
        sendMessage: vi.fn(),
        getURL: (path: string) => `chrome-extension://test/${path}`,
        getManifest: () => ({manifest_version: 3}),
    },
    storage: {
        local: {
            get: vi.fn(async () => ({})),
            set: vi.fn(async () => undefined),
            onChanged: createEvent(),
        },
    },
    tabs: {
        get: vi.fn(),
        query: vi.fn(async (): Promise<{ id?: number }[]> => []),
        sendMessage: vi.fn(async () => undefined),
        onRemoved: createEvent(),
        onUpdated: createEvent(),
    },
    cookies: {
        getAll: vi.fn(async (): Promise<{ name: string, value: string }[]> => []),
    },
}
