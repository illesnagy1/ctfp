package com.ctfp.domain.dao

import com.ctfp.domain.model.TimestampedTable
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.dao.EntityChangeType
import org.jetbrains.exposed.v1.dao.EntityHook
import org.jetbrains.exposed.v1.dao.IntEntity
import org.jetbrains.exposed.v1.dao.IntEntityClass
import org.jetbrains.exposed.v1.dao.toEntity
import kotlin.time.Clock

abstract class TimestampedEntity(
    id: EntityID<Int>,
    table: TimestampedTable,
) : IntEntity(id) {
    val createdAt by table.createdAt
    var updatedAt by table.updatedAt
}

/**
 * Sets `updatedAt` whenever an entity of this class is updated through the DAO (not through DSL updates), as in
 * https://www.jetbrains.com/help/exposed/dao-crud-operations.html#auto-fill-columns-on-entity-change.
 */
abstract class TimestampedEntityClass<E : TimestampedEntity>(
    table: TimestampedTable,
) : IntEntityClass<E>(table) {
    init {
        EntityHook.subscribe { change ->
            if (change.changeType != EntityChangeType.Updated) return@subscribe
            val entity = change.toEntity(this) ?: return@subscribe
            // Set already: either by this hook, which would otherwise trigger itself, or on purpose.
            @Suppress("UNCHECKED_CAST")
            if (entity.writeValues[table.updatedAt as Column<Any?>] == null) entity.updatedAt = Clock.System.now()
        }
    }
}
