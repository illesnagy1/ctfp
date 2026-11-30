package com.ctfp.dto

import com.ctfp.domain.dao.FlagDAO
import io.ktor.openapi.JsonSchema
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** An accepted answer of the challenge in the path; any one of a challenge's flags solves it. */
@Serializable
data class FlagRequest(
    @JsonSchema.Description("The flag itself, or a regular expression (Java syntax) a whole submission must match if isRegex.")
    @JsonSchema.MinLength(1)
    @JsonSchema.MaxLength(Limits.FLAG_PATTERN_MAX)
    val pattern: String,
    val isCaseSensitive: Boolean = true,
    val isRegex: Boolean = false,
    val sortOrder: Int = 1,
)

@Serializable
data class FlagResponse(
    val id: Int,
    val challengeId: Int,
    val pattern: String,
    val isCaseSensitive: Boolean,
    val isRegex: Boolean,
    val sortOrder: Int,
    val createdAt: Instant,
)

/** Everything but the challenge, which comes from the path. */
fun FlagDAO.apply(dto: FlagRequest) {
    pattern = dto.pattern
    isCaseSensitive = dto.isCaseSensitive
    isRegex = dto.isRegex
    sortOrder = dto.sortOrder
}

fun FlagDAO.toDto() =
    FlagResponse(
        id = id.value,
        challengeId = challenge.id.value,
        pattern = pattern,
        isCaseSensitive = isCaseSensitive,
        isRegex = isRegex,
        sortOrder = sortOrder,
        createdAt = createdAt,
    )
