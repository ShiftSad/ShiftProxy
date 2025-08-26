package dev.shiftsad.proxy.config

data class ProxyConfig(
    val sendProxyProtocol: Boolean = false
)

fun parseBoolEnv(name: String, default: Boolean = false): Boolean {
    val v = System.getenv(name) ?: return default
    return when (v.trim().lowercase()) {
        "1", "true", "yes", "on" -> true
        "0", "false", "no", "off" -> false
        else -> default
    }
}

