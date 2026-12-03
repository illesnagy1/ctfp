package com.ctfp.domain.db

import com.ctfp.plugins.allTables
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.deleteAll

/** Deletes every row of every table. sortTablesByReferences lists referenced tables first, so reversed, no foreign key blocks a delete. */
fun JdbcTransaction.clearAllTables() {
    SchemaUtils.sortTablesByReferences(allTables.asList()).asReversed().forEach { it.deleteAll() }
}
