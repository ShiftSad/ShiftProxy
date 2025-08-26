package dev.shiftsad.proxy.repository

import com.github.benmanes.caffeine.cache.Caffeine
import redis.clients.jedis.JedisPool
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit

class PortMappingRepository(
    private val jedisPool: JedisPool
) {

    private val cache = Caffeine.newBuilder()
        .expireAfterAccess(1, TimeUnit.MINUTES)
        .maximumSize(1000)
        .build<Int, InetSocketAddress?>()

    private val redisKey = "port_mapping:"

    fun getMapping(port: Int): InetSocketAddress? {
        return cache.get(port, this::loadFromRedis)
    }

    fun setMapping(port: Int, target: InetSocketAddress) {
        jedisPool.resource.use { jedis ->
            jedis.hset(redisKey, port.toString(), "${target.hostString}:${target.port}")
        }
        cache.put(port, target)
    }

    fun removeMapping(port: Int) {
        jedisPool.resource.use { jedis ->
            jedis.hdel(redisKey, port.toString())
        }
        cache.invalidate(port)
    }

    fun getAll(): Map<Int, InetSocketAddress> {
        jedisPool.resource.use { jedis ->
            val all = jedis.hgetAll(redisKey)
            return all.mapKeys { it.key.toInt() }
                .mapValues {
                    val (host, port) = it.value.split(":")
                    InetSocketAddress(host, port.toInt())
                }
        }
    }

    private fun loadFromRedis(port: Int): InetSocketAddress? {
        jedisPool.resource.use { jedis ->
            val target = jedis.hget(redisKey, port.toString()) ?: return null
            val (host, p) = target.split(":")
            return InetSocketAddress(host, p.toInt())
        }
    }
}