package dev.shiftsad.proxy

import dev.shiftsad.proxy.controller.RedisController
import dev.shiftsad.proxy.repository.DomainMappingRepository
import org.koin.dsl.module
import redis.clients.jedis.JedisPool

val redisModule = module {
    single { JedisPool("localhost", 6379) }
    single { DomainMappingRepository(get()) }
    single { RedisController(get()) }
}