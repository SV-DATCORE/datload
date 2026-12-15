const MAX_FILE_NAME_LENGTH = 120
const FALLBACK_FILE_NAME = "video"

const CONTROL_CHARACTERS = /[\u0000-\u001F\u007F-\u009F]/g
// zero width and text direction characters, they can make a name look like another one
const INVISIBLE_CHARACTERS = /[​-‏‪-‮⁠-⁩﻿]/g
const FORBIDDEN_CHARACTERS = /[<>:"/\\|?*]/g
const LEADING_OR_TRAILING_DOTS_AND_SPACES = /^[.\s]+|[.\s]+$/g
const WINDOWS_RESERVED_NAMES = /^(con|prn|aux|nul|com\d|lpt\d)$/i

/**
 * Page titles are chosen by websites, so they must not be able to pick a folder
 * or to produce a name the operating system refuses.
 */
export function sanitizeFileName(name: string): string {
    const cleaned = name
        .replace(INVISIBLE_CHARACTERS, "")
        .replace(CONTROL_CHARACTERS, " ")
        .replace(FORBIDDEN_CHARACTERS, "_")
        .replace(/\s+/g, " ")
        .replace(LEADING_OR_TRAILING_DOTS_AND_SPACES, "")
    const shortened = [...cleaned]
        .slice(0, MAX_FILE_NAME_LENGTH)
        .join("")
        .replace(LEADING_OR_TRAILING_DOTS_AND_SPACES, "")
    if (shortened.length === 0) {
        return FALLBACK_FILE_NAME
    }
    return WINDOWS_RESERVED_NAMES.test(shortened) ? `_${shortened}` : shortened
}
