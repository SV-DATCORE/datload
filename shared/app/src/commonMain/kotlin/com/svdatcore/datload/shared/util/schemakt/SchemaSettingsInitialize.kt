package com.svdatcore.datload.shared.util.schemakt

import io.github.amir1376.schemakt.Schema

fun Schema.Companion.initializeForDatload() {
    Schema.Settings.defaultStrict = false
}