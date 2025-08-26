package dev.shiftsad.proxy.routes

import dev.shiftsad.proxy.controller.RedisController
import dev.shiftsad.proxy.dto.PortMappingRequest
import dev.shiftsad.proxy.dto.PortMappingResponse
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.java.KoinJavaComponent.inject

fun Route.configurePortRoutes() {
    val controller: RedisController by inject(RedisController::class.java)

    post("/ports") {
        val req = call.receive<PortMappingRequest>()
        controller.addOrUpdateMapping(req.port, req.host, req.targetPort)
        call.respond(mapOf("status" to "ok"))
    }

    delete("/ports/{port}") {
        val port = call.parameters["port"]?.toIntOrNull()
        if (port == null) {
            call.respond(mapOf("error" to "Invalid port"))
            return@delete
        }
        controller.deleteMapping(port)
        call.respond(mapOf("status" to "deleted"))
    }

    get("/ports/{port}") {
        val port = call.parameters["port"]?.toIntOrNull()
        if (port == null) {
            call.respond(mapOf("error" to "Invalid port"))
            return@get
        }
        val mapping = controller.resolvePort(port)
        if (mapping == null) {
            call.respond(mapOf("error" to "Not found"))
            return@get
        }
        call.respond(
            PortMappingResponse(
                port,
                "${mapping.hostString}:${mapping.port}"
            )
        )
    }

    get("/ports") {
        call.respond(controller.getAllMappings())
    }
}