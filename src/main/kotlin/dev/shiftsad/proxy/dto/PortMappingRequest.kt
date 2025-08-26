package dev.shiftsad.proxy.dto

import kotlinx.serialization.Serializable

@Serializable
data class PortMappingRequest(
    val port: Int,
    val host: String,
    val targetPort: Int
)