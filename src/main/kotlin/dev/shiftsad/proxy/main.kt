package dev.shiftsad.proxy

fun main() {
    TcpProxy(
        "10.10.0.2",
        25565,
        25565
    ).start()
}