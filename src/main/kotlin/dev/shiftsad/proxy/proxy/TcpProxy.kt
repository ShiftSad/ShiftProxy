package dev.shiftsad.proxy.proxy

import io.netty.bootstrap.ServerBootstrap
import io.netty.channel.*
import io.netty.channel.nio.NioEventLoopGroup
import io.netty.channel.socket.SocketChannel
import io.netty.channel.socket.nio.NioServerSocketChannel
import org.slf4j.LoggerFactory

class TcpProxy(
    private val localPort: Int
) {
    private val bossGroup: EventLoopGroup = NioEventLoopGroup(1)
    private val workerGroup: EventLoopGroup = NioEventLoopGroup()
    private var channel: Channel? = null

    private val logger = LoggerFactory.getLogger(TcpProxy::class.java)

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
                logger.info("TCP Proxy started on port {}", localPort)
            } else {
                logger.error("Failed to bind TCP Proxy on port {}", localPort, future.cause())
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