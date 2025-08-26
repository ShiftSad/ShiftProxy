package dev.shiftsad.proxy.proxy

import io.netty.bootstrap.ServerBootstrap
import io.netty.channel.Channel
import io.netty.channel.ChannelFuture
import io.netty.channel.ChannelInitializer
import io.netty.channel.ChannelOption
import io.netty.channel.EventLoopGroup
import io.netty.channel.nio.NioEventLoopGroup
import io.netty.channel.socket.SocketChannel
import io.netty.channel.socket.nio.NioServerSocketChannel

class TcpProxy(
    private val localPort: Int
) {
    private val bossGroup: EventLoopGroup = NioEventLoopGroup(1)
    private val workerGroup: EventLoopGroup = NioEventLoopGroup()
    private var channel: Channel? = null

    fun start() {
        val b = ServerBootstrap()
            .group(bossGroup, workerGroup)
            .channel(NioServerSocketChannel::class.java)
            .childHandler(object : ChannelInitializer<SocketChannel>() {
                override fun initChannel(ch: SocketChannel) {
                    ch.pipeline().addLast(ProxyFrontendHandler())
                }
            })
            .childOption(ChannelOption.AUTO_READ, false)

        b.bind(localPort).addListener { future ->
            if (future.isSuccess) {
                channel = (future as ChannelFuture).channel()
                println("TCP Proxy started on port $localPort")
            } else {
                println("Failed to bind TCP Proxy on port $localPort")
                future.cause().printStackTrace()
            }
        }
    }

    fun stop() {
        try {
            channel?.close()?.sync()
        } finally {
            bossGroup.shutdownGracefully()
            workerGroup.shutdownGracefully()
        }
    }
}