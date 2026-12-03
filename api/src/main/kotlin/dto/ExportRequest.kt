package com.ctfp.dto

import io.ktor.openapi.JsonSchema
import kotlinx.serialization.Serializable

@Serializable
data class ExportRequest(
    @JsonSchema.Description("Encrypts the archive with AES-256 and this password; empty or missing: not encrypted.")
    val password: String? = null,
)
