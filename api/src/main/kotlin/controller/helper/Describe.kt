package com.ctfp.controller.helper

import com.ctfp.dto.ProblemDetails
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.openapi.jsonSchema
import io.ktor.server.routing.Route
import io.ktor.server.routing.openapi.describe

/**
 * Names this route's operation ([id] becomes the generated client's function name) and documents the errors it can
 * return, as [ProblemDetails] (RFC 9457), plus the 429 (rate limits) and 500 any route can. They are sent by
 * StatusPages (and the auth challenge), so OpenAPI inference can't see them.
 */
fun Route.operation(
    id: String,
    vararg errors: HttpStatusCode,
): Route =
    describe {
        operationId = id
        responses {
            for (status in buildList {
                addAll(errors.toList())
                add(HttpStatusCode.TooManyRequests)
                add(HttpStatusCode.InternalServerError)
            }) {
                status {
                    description = status.description
                    ContentType.Application.ProblemJson {
                        schema = jsonSchema<ProblemDetails>()
                    }
                }
            }
        }
    }
