package com.ctfp.domain.model

import com.ctfp.dto.Limits
import org.jetbrains.exposed.v1.datetime.CurrentTimestamp
import org.jetbrains.exposed.v1.datetime.timestamp

object ChallengeTable : TimestampedTable() {
    val title = varchar("title", 255).uniqueIndex()
    val description = text("description").nullable()
    val author = varchar("author", Limits.SHORT_TEXT_MAX).nullable()
    val connectionInfo = varchar("connection_info", Limits.CONNECTION_INFO_MAX).nullable()
    val isVisible = bool("is_visible").default(true)
    val publishAt = timestamp("publish_at").defaultExpression(CurrentTimestamp)
    val maxAttempts = integer("max_attempts")
    val categories = array<String>("categories")
    val timeLimit = integer("time_limit")
    val baseValue = integer("base_value")
    val decayValue = integer("decay_value").nullable()
    val minValue = integer("min_value").nullable()
    val decayFun = varchar("decay_fun", 50).default("static")
}
