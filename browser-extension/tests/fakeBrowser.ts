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
        onMessageExternal: createEvent(),
        sendMessage: vi.fn(),
        getURL: (path: string) => `chrome-extension://test/${path}`,
        getManifest: () => ({manifest_version: 3}),
        getPlatformInfo: vi.fn(async () => ({os: "win", arch: "x86-64"})),
    },
    management: {
        uninstallSelf: vi.fn(async () => undefined),
    },
    storage: {
        local: {
            get: vi.fn(async () => ({})),
            set: vi.fn(async () => undefined),
            onChanged: createEvent(),
        },
    },
    permissions: {
        contains: vi.fn(async () => false),
        onAdded: createEvent(),
        onRemoved: createEvent(),
    },
    tabs: {
        onCreated: createEvent(),
        get: vi.fn(async (id: number): Promise<{ id: number, incognito: boolean, cookieStoreId?: string }> => ({id, incognito: false})),
        query: vi.fn(async (): Promise<{ id?: number }[]> => []),
        sendMessage: vi.fn(async () => undefined),
        onRemoved: createEvent(),
        onUpdated: createEvent(),
    },
    cookies: {
        getAll: vi.fn(async (): Promise<{ name: string, value: string }[]> => []),
        getAllCookieStores: vi.fn(async (): Promise<{ id: string, tabIds: number[] }[]> => []),
    },
    contextMenus: {
        create: vi.fn(),
        removeAll: vi.fn(async () => undefined),
        onClicked: createEvent(),
    },
    webRequest: {
        onSendHeaders: createEvent(),
        onHeadersReceived: createEvent(),
        onErrorOccurred: createEvent(),
        onResponseStarted: createEvent(),
        onCompleted: createEvent(),
    },
    downloads: {
        onCreated: createEvent(),
        cancel: vi.fn(async (_id: number) => undefined),
        erase: vi.fn(async () => []),
        pause: vi.fn(async (_id: number) => undefined),
        resume: vi.fn(async (_id: number) => undefined),
    },
}
