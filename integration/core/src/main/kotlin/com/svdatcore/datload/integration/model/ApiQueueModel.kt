package com.svdatcore.datload.integration.model

import kotlinx.serialization.Serializable

@Serializable
data class ApiQueueModel(
    val id: Long,
    val name: String,
)
