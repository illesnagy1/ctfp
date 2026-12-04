package com.ctfp.service

import com.ctfp.domain.dao.PageDAO
import com.ctfp.domain.model.PageTable
import com.ctfp.dto.PageRequest
import com.ctfp.dto.PageResponse
import com.ctfp.dto.apply
import com.ctfp.dto.toDto

class PageService :
    DefaultService<Int, PageDAO, PageRequest, PageResponse>(
        dao = PageDAO,
        table = PageTable,
        apply = PageDAO::apply,
        toDto = PageDAO::toDto,
    )
