package com.ctfp.service

import com.ctfp.domain.dao.EmailTemplateDAO
import com.ctfp.domain.model.EmailTemplateTable
import com.ctfp.dto.EmailTemplateRequest
import com.ctfp.dto.EmailTemplateResponse
import com.ctfp.dto.apply
import com.ctfp.dto.toDto

class EmailTemplateService :
    DefaultService<Int, EmailTemplateDAO, EmailTemplateRequest, EmailTemplateResponse>(
        dao = EmailTemplateDAO,
        table = EmailTemplateTable,
        apply = EmailTemplateDAO::apply,
        toDto = EmailTemplateDAO::toDto,
    )
