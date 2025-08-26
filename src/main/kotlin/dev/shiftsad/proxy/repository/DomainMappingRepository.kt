package dev.shiftsad.proxy.repository

import com.github.benmanes.caffeine.cache.Caffeine
import redis.clients.jedis.JedisPool
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit

class DomainMappingRepository(
    private val jedisPool: JedisPool
) {
    private val cache = Caffeine.newBuilder()
        .expireAfterAccess(1, TimeUnit.MINUTES)
        .maximumSize(5000)
        .build<String, InetSocketAddress?>()

    private val redisKey = "domain_mapping:"

    fun getMapping(domain: String): InetSocketAddress? {
        val key = domain.lowercase()
        return cache.get(key) { loadFromRedis(it) }
    }

    fun setMapping(domain: String, target: InetSocketAddress) {
        val key = domain.lowercase()
        jedisPool.resource.use { jedis ->
            jedis.hset(redisKey, key, "${target.hostString}:${target.port}")
        }
        cache.put(key, target)
    }

    fun removeMapping(domain: String) {
        val key = domain.lowercase()
        jedisPool.resource.use { jedis ->
            jedis.hdel(redisKey, key)
        }
        cache.invalidate(key)
    }

    fun getAll(): Map<String, InetSocketAddress> {
        jedisPool.resource.use { jedis ->
            val all = jedis.hgetAll(redisKey)
            return all.mapValues { (_, v) ->
                val (host, port) = v.split(":")
                InetSocketAddress(host, port.toInt())
            }
        }
    }

    private fun loadFromRedis(domain: String): InetSocketAddress? {
        val key = domain.lowercase()
        jedisPool.resource.use { jedis ->
            val target = jedis.hget(redisKey, key) ?: return null
            val (host, p) = target.split(":")
            return InetSocketAddress(host, p.toInt())
        }
    }
}

