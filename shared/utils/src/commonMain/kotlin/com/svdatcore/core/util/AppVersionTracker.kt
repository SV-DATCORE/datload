package com.svdatcore.core.util

import io.github.z4kn4fein.semver.Version

class AppVersionTracker(
    val previousVersion: () -> Version?,
    val currentVersion: Version,
) {
    fun isUpgraded(): Boolean {
        val previousVersion = previousVersion() ?: return false
        return previousVersion < currentVersion
    }
}
