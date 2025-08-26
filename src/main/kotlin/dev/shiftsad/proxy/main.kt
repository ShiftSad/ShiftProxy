package dev.shiftsad.proxy

import dev.shiftsad.proxy.proxy.TcpProxy
import dev.shiftsad.proxy.repository.PortMappingRepository
import org.koin.core.context.GlobalContext.startKoin
import org.koin.dsl.module
import redis.clients.jedis.JedisPool

fun main() {
    val redisModule = module {
        single { JedisPool("localhost", 6379) }
        single { PortMappingRepository(get()) }
    }

    startKoin {
        printLogger()
        modules(redisModule)
    }

    TcpProxy(
        localPort = 8080
    ).start()
}