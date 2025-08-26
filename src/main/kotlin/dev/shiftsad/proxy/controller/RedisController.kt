package dev.shiftsad.proxy.controller

import dev.shiftsad.proxy.repository.DomainMappingRepository
import java.net.InetSocketAddress

class RedisController(
    private val repository: DomainMappingRepository
) {
    fun resolveDomain(domain: String): InetSocketAddress? {
        return repository.getMapping(domain)
    }

    fun addOrUpdateMapping(domain: String, host: String, targetPort: Int) {
        repository.setMapping(domain, InetSocketAddress(host, targetPort))
    }

    fun deleteMapping(domain: String) {
        repository.removeMapping(domain)
    }

    fun getAllMappings(): Map<String, InetSocketAddress> {
        return repository.getAll()
    }
}
