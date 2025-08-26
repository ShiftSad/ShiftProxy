package dev.shiftsad.proxy

import dev.shiftsad.proxy.proxy.TcpProxy
import dev.shiftsad.proxy.routes.configurePortRoutes
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import org.koin.core.context.GlobalContext.startKoin

fun main() {
    startKoin {
        printLogger()
        modules(redisModule)
    }

    val proxy = TcpProxy(
        localPort = 25565
    )
    proxy.start()

    embeddedServer(Netty, port = 8080) {
        install(ContentNegotiation) {
            json()
        }

        routing {
            configurePortRoutes()
        }
    }.start(wait = true)

    Runtime.getRuntime().addShutdownHook(Thread { proxy.stop() })
}