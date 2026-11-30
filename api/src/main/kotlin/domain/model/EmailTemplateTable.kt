package com.ctfp.domain.model

object EmailTemplateTable : TimestampedTable() {
    val subject = varchar("subject", 255).uniqueIndex()
    val body = text("body")
}
