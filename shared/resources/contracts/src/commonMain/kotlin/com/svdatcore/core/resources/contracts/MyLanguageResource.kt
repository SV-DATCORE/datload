package com.svdatcore.core.resources.contracts


sealed interface MyLanguageResource {
    val language: String
    val getData: suspend () -> ByteArray

    data class BundledLanguageResource(
        override val language: String,
        override val getData: suspend () -> ByteArray,
    ) : MyLanguageResource
}
