package com.ctfp.domain.model

import com.ctfp.dto.Limits

object PageTable : TimestampedTable() {
    val title = varchar("title", 255)
    val route = varchar("route", 255)
    val language = varchar("language", Limits.LANGUAGE_TAG_MAX).default("en")
    val format = varchar("format", 255)
    val targetBlank = bool("target_blank").default(false)
    val body = text("body")
    val isHidden = bool("is_hidden").default(false)
    val isPrivate = bool("is_protected").default(false)

    init {
        uniqueIndex(route, language)
    }
}
