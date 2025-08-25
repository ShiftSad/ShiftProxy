package dev.shiftsad.proxy

import io.netty.bootstrap.Bootstrap
import io.netty.buffer.Unpooled
import io.netty.channel.Channel
import io.netty.channel.ChannelFutureListener
import io.netty.channel.ChannelHandlerAdapter
import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelInboundHandlerAdapter
import io.netty.channel.ChannelInitializer
import io.netty.channel.ChannelOption
import io.netty.channel.socket.SocketChannel
import io.netty.channel.socket.nio.NioSocketChannel

class ProxyFrontendHandler(
    private val remoteHost: String,
    private val remotePort: Int
) : ChannelHandlerAdapter() {

    @Volatile
    private var outboundChannel: Channel? = null

    override fun channelActive(ctx: ChannelHandlerContext) {
        val inboundChannel = ctx.channel()

        val b = Bootstrap()
        b.group(inboundChannel.eventLoop())
            .channel(NioSocketChannel::class.java)
            .option(ChannelOption.AUTO_READ, false)
            .handler(object : ChannelInitializer<SocketChannel>() {
                override fun initChannel(ch: SocketChannel) {
                    ch.pipeline().addLast(ProxyBackendHandler(inboundChannel))
                }
            })

        val f = b.connect(remoteHost, remotePort)
        outboundChannel = f.channel()
        f.addListener { future ->
            if (future.isSuccess) inboundChannel.read()
            else inboundChannel.close()
        }
    }

    override fun channelRead(ctx: ChannelHandlerContext, msg: Any) {
        outboundChannel?.takeIf { it.isActive }?.writeAndFlush(msg)?.addListener { future ->
            if (future.isSuccess) ctx.channel().read()
            else ctx.channel().close()
        }
    }

    override fun channelInactive(ctx: ChannelHandlerContext) {
        outboundChannel?.let { closeOnFlush(it) }
    }

    override fun exceptionCaught(ctx: ChannelHandlerContext, cause: Throwable) {
        cause.printStackTrace()
        closeOnFlush(ctx.channel())
    }

    companion object {
        fun closeOnFlush(ch: Channel) {
            if (!ch.isActive) return
            ch.writeAndFlush(Unpooled.EMPTY_BUFFER).addListener(ChannelFutureListener.CLOSE)
        }
    }
}