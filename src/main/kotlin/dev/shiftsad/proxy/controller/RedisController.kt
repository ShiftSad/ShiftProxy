package dev.shiftsad.proxy.controller

import dev.shiftsad.proxy.repository.PortMappingRepository
import java.net.InetSocketAddress

class RedisController(
    private val repository: PortMappingRepository
) {
    fun resolvePort(port: Int): InetSocketAddress? {
        return repository.getMapping(port)
    }

    fun addOrUpdateMapping(port: Int, host: String, targetPort: Int) {
        repository.setMapping(port, InetSocketAddress(host, targetPort))
    }

    fun deleteMapping(port: Int) {
        repository.removeMapping(port)
    }

    fun getAllMappings(): Map<Int, InetSocketAddress> {
        return repository.getAll()
    }
}
