package dev.shiftsad.proxy.routes

import dev.shiftsad.proxy.controller.RedisController
import dev.shiftsad.proxy.dto.DomainMappingRequest
import dev.shiftsad.proxy.dto.DomainMappingResponse
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.java.KoinJavaComponent.inject

fun Route.configureDomainRoutes() {
    val controller: RedisController by inject(RedisController::class.java)

    post("/domains") {
        val req = call.receive<DomainMappingRequest>()
        controller.addOrUpdateMapping(req.domain, req.host, req.targetPort)
        call.respond(mapOf("status" to "ok"))
    }

    delete("/domains/{domain}") {
        val domain = call.parameters["domain"]
        if (domain.isNullOrBlank()) {
            call.respond(mapOf("error" to "Invalid domain"))
            return@delete
        }
        controller.deleteMapping(domain)
        call.respond(mapOf("status" to "deleted"))
    }

    get("/domains/{domain}") {
        val domain = call.parameters["domain"]
        if (domain.isNullOrBlank()) {
            call.respond(mapOf("error" to "Invalid domain"))
            return@get
        }
        val mapping = controller.resolveDomain(domain)
        if (mapping == null) {
            call.respond(mapOf("error" to "Not found"))
            return@get
        }
        call.respond(
            DomainMappingResponse(
                domain = domain,
                target = "${mapping.hostString}:${mapping.port}"
            )
        )
    }

    get("/domains") {
        val mappings = controller.getAllMappings().mapValues { (_, addr) -> "${addr.hostString}:${addr.port}" }
        call.respond(mappings)
    }
}