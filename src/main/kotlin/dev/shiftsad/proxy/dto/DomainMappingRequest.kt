package dev.shiftsad.proxy.dto

import kotlinx.serialization.Serializable

@Serializable
data class DomainMappingRequest(
    val domain: String,
    val host: String,
    val targetPort: Int
)