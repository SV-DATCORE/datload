import browser from "webextension-polyfill";
import {run} from "~/utils/ScopeFunctions";
import Constants from "~/utils/Constants";
import * as z from "~/utils/Zod";
import {lazy} from "~/utils/Lazy";
import {isMac, isMobile} from "~/utils/platform/Platform";
import {BehaviorSubject, Observable} from "rxjs";
import {isChrome} from "~/utils/ExtensionInfo";

let _currentConfig: Config | null = null

let _onChanged: BehaviorSubject<Config> | null = null

function setCurrentConfig(config: Config) {
    const parsedConfig: Config = ConfigType.parse(config);
    _currentConfig = parsedConfig
    if (_onChanged == null) {
        _onChanged = new BehaviorSubject(parsedConfig)
    } else {
        _onChanged.next(parsedConfig)
    }
}

export async function setConfigItem<K extends keyof Config>(key: K, value: Config[K]) {
    await browser.storage.local.set({
        [key]: value,
        ...(key === "registeredFileTypes" && {[FILE_TYPES_VERSION_KEY]: FILE_TYPES_VERSION}),
    })
}


let _latestReading = 0

async function readConfig() {
    const reading = ++_latestReading
    const config = await getConfigsFromStorageOrDefault()
    // answers can come in another order: the last question has the most recent values
    if (reading === _latestReading || _currentConfig === null) {
        setCurrentConfig(config)
    }
}

export async function boot() {
    if (_currentConfig === null) {
        // before the first reading, otherwise a change made in the meantime is lost
        browser.storage.local.onChanged.addListener(() => {
            run(readConfig)
        })
        await readConfig()
        return true
    }
    return false
}

export function getLatestConfig() {
    if (_currentConfig == null) {
        throw new Error("Please first call boot config")
    }
    return _currentConfig
}

export function getOnChanged(): Observable<Config> {
    if (_onChanged == null) {
        throw new Error("Please first call boot config")
    }
    return _onChanged
}

export const MIN_ALLOWED_PORT = 1024
export const MAX_ALLOWED_PORT = 65535

const FILE_TYPES_OF_1_0_0 = [
    "zip", "rar", "7z", "iso", "tar", "gz",
    "exe", "msi", "deb", "jar", "apk", "bin",
    "mp3", "aac",
    "pdf",
    "mp4", "3gp", "avi", "mkv", "wav", "mpeg",
    "srt",
]

const DEFAULT_FILE_TYPES = [
    ...FILE_TYPES_OF_1_0_0,
    "bz2", "xz",
    "docx", "doc", "pptx", "ppt", "xlsx", "xls", "odt", "ods", "odp",
    "epub", "csv", "ipynb",
    "webm", "mov", "m4a", "ogg", "opus", "flac",
    "vtt",
]

// saved with the list of the user, whose missing types are then a choice
const FILE_TYPES_VERSION_KEY = "registeredFileTypesVersion"
const FILE_TYPES_VERSION = 2

/**
 * The settings page of 1.0.0 saved the default list as soon as it was opened.
 * A list that still has all of these types gets the new ones; a shorter one was changed on purpose.
 */
function addNewFileTypes(fileTypes: string[]): string[] {
    return FILE_TYPES_OF_1_0_0.every(type => fileTypes.includes(type))
        ? [...new Set([...fileTypes, ...DEFAULT_FILE_TYPES])]
        : fileTypes
}

/**
 * ensure all keys have a catch block
 * otherwise the parse may fail!
 */
const ConfigType = z.object({
    autoCaptureLinks: z.boolean().catch(true),
    popupEnabled: z.boolean().catch(() => {
        return !isMobile()
    }),
    // download button displayed on the videos of web pages
    videoButtonEnabled: z.boolean().catch(true),
    contextMenuEnabled: z.boolean().catch(true),
    port: z.int()
        .min(MIN_ALLOWED_PORT)
        .max(MAX_ALLOWED_PORT)
        .catch(Constants.defaultPort),
    sendHeaders: z.boolean().catch(true),
    useDeeplink: z.boolean().catch(() => {
        return isMobile()
    }),
    useDeeplinkAsFallback: z.boolean().catch(false),
    // Browsers like Chromium block custom protocol navigation without a user gesture,
    // so the user picks how to download on an extension page instead.
    useDeeplinkChoicePage: z.boolean().catch(() => {
        return isChrome()
    }),
    registeredFileTypes: z.array(z.string()).catch(DEFAULT_FILE_TYPES),
    allowPassDownloadIfAppNotRespond: z.boolean().catch(true),
    closeNewTabIfItWasCaptured: z.boolean().catch(true),
    silentAddDownload: z.boolean().catch(false),
    silentStartDownload: z.boolean().catch(false),
    blacklistedUrls: z.array(z.string()).catch([]),
    // minimum file size to capture in kilobytes. 0 = no minimum (capture all sizes)
    captureFileSizeMinimumKb: z.int().catch(0),
    bypassShortcut: z.string().catch(() => {
        if (isMac()) {
            return "Backspace"
        }
        return "Delete"
    }),
    apiKey: z.string().catch(""),
})

export type Config = z.infer<typeof ConfigType>
export const configKeys: ReadonlyArray<keyof Config> = ConfigType.keyof().options

/** Everything the storage keeps about the settings. */
export const STORED_SETTING_KEYS: string[] = [...configKeys, FILE_TYPES_VERSION_KEY]

const _defaultConfig = lazy(() => {
    return ConfigType.parse({})
})

export function getDefaultConfig() {
    return _defaultConfig.get()
}

async function getConfigsFromStorageOrDefault(): Promise<Config> {
    try {
        const records = await browser.storage.local.get(STORED_SETTING_KEYS);
        const config = ConfigType.parse(records);
        return records[FILE_TYPES_VERSION_KEY] === undefined
            ? {...config, registeredFileTypes: addNewFileTypes(config.registeredFileTypes)}
            : config;
    } catch (e) {
        console.error("fail to parse config from the browser storage", e)
        return getDefaultConfig();
    }
}
