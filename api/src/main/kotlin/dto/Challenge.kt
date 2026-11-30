package com.ctfp.dto

import com.ctfp.domain.dao.ChallengeDAO
import io.ktor.openapi.JsonSchema
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** How a challenge's value drops as more players solve it; stored lowercase in `challenge.decay_fun`. */
@Serializable
enum class DecayFunction {
    @SerialName("static")
    STATIC,

    @SerialName("linear")
    LINEAR,

    @SerialName("logarithmic")
    LOGARITHMIC,

    @SerialName("parabolic")
    PARABOLIC,
}

@Serializable
data class ChallengeRequest(
    @JsonSchema.MinLength(1)
    @JsonSchema.MaxLength(Limits.TITLE_MAX)
    val title: String,
    @JsonSchema.Description("Markdown; inline HTML is sanitized when shown.")
    val description: String?,
    @JsonSchema.Description("Who made the challenge, shown to players.")
    @JsonSchema.MaxLength(Limits.SHORT_TEXT_MAX)
    val author: String? = null,
    @JsonSchema.Description("How to reach the challenge, e.g. `nc host 1337` or a URL; players can copy it.")
    @JsonSchema.MaxLength(Limits.CONNECTION_INFO_MAX)
    val connectionInfo: String? = null,
    val isVisible: Boolean = true,
    val publishAt: Instant,
    @JsonSchema.Description("Wrong guesses allowed per player; 0 means no limit.")
    @JsonSchema.Minimum(0.0)
    val maxAttempts: Int,
    val categories: List<String>,
    @JsonSchema.Description("Seconds to solve after starting; 0 means no limit.")
    @JsonSchema.Minimum(0.0)
    val timeLimit: Int,
    @JsonSchema.Description("Points before any decay")
    @JsonSchema.Minimum(0.0)
    val baseValue: Int,
    @JsonSchema.Description("How fast the value drops with solves; required unless decayFun is static.")
    @JsonSchema.Minimum(0.0)
    val decayValue: Int? = null,
    @JsonSchema.Description("The value never drops below this; at most baseValue. Required unless decayFun is static.")
    @JsonSchema.Minimum(0.0)
    val minValue: Int? = null,
    val decayFun: DecayFunction = DecayFunction.STATIC,
)

@Serializable
data class ChallengeResponse(
    val id: Int,
    val title: String,
    val description: String?,
    val author: String?,
    @JsonSchema.Description("Like the description, players get it once they start a timed challenge.")
    val connectionInfo: String?,
    val isVisible: Boolean = true,
    val publishAt: Instant,
    val maxAttempts: Int,
    val categories: List<String>,
    val timeLimit: Int,
    val baseValue: Int,
    val decayValue: Int?,
    val minValue: Int?,
    val decayFun: DecayFunction,
    val createdAt: Instant,
    val updatedAt: Instant,
    @JsonSchema.Description("Points each solver gets now; decays from baseValue as more players solve it.")
    val value: Int = 0,
    @JsonSchema.Description("Ranked players who solved it; hidden, banned and admin accounts don't count.")
    val solves: Int = 0,
    @JsonSchema.Description("Whether the caller solved it; null for guests.")
    val solved: Boolean? = null,
    @JsonSchema.Description("Wrong guesses the caller has left; null for guests, once solved, and without a limit.")
    val attemptsLeft: Int? = null,
    @JsonSchema.Description(
        "When the caller started this timed challenge; its time limit counts from here. Until then players get no description.",
    )
    val startedAt: Instant? = null,
)

fun ChallengeDAO.apply(dto: ChallengeRequest) {
    title = dto.title
    description = dto.description
    author = dto.author
    connectionInfo = dto.connectionInfo
    isVisible = dto.isVisible
    publishAt = dto.publishAt
    maxAttempts = dto.maxAttempts
    categories = dto.categories
    timeLimit = dto.timeLimit
    baseValue = dto.baseValue
    decayValue = dto.decayValue
    minValue = dto.minValue
    decayFun = dto.decayFun.name.lowercase()
}

fun ChallengeDAO.toDto() =
    ChallengeResponse(
        id = id.value,
        title = title,
        description = description,
        author = author,
        connectionInfo = connectionInfo,
        isVisible = isVisible,
        publishAt = publishAt,
        maxAttempts = maxAttempts,
        categories = categories,
        timeLimit = timeLimit,
        baseValue = baseValue,
        decayValue = decayValue,
        minValue = minValue,
        decayFun = DecayFunction.valueOf(decayFun.uppercase()),
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
