package dev.shiftsad.proxy.dto

import kotlinx.serialization.Serializable

@Serializable
data class DomainMappingResponse(
    val domain: String,
    val target: String
)