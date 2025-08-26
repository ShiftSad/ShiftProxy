package dev.shiftsad.proxy.dto

import kotlinx.serialization.Serializable

@Serializable
data class PortMappingResponse(
    val port: Int,
    val target: String
)