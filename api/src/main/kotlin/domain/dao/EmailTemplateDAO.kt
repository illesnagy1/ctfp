package com.ctfp.domain.dao

import com.ctfp.domain.model.EmailTemplateTable
import org.jetbrains.exposed.v1.core.dao.id.EntityID

class EmailTemplateDAO(
    id: EntityID<Int>,
) : TimestampedEntity(id, EmailTemplateTable) {
    companion object : TimestampedEntityClass<EmailTemplateDAO>(EmailTemplateTable)

    var subject by EmailTemplateTable.subject
    var body by EmailTemplateTable.body
}
