package dev.shiftsad.proxy

fun main() {
    TcpProxy(
        "10.10.0.2",
        30000,
        25565,
    ).start()
}