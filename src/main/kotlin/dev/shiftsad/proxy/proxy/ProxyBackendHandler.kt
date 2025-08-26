package dev.shiftsad.proxy.proxy

import io.netty.buffer.Unpooled
import io.netty.channel.*

class ProxyBackendHandler(private val inboundChannel: Channel) :
    ChannelInboundHandlerAdapter() {

    override fun channelActive(ctx: ChannelHandlerContext) {
        ctx.read()
        ctx.write(Unpooled.EMPTY_BUFFER)
    }

    override fun channelRead(ctx: ChannelHandlerContext, msg: Any) {
        inboundChannel.writeAndFlush(msg).addListener { future ->
            if (future.isSuccess) {
                ctx.channel().read()
            } else {
                ctx.channel().close()
            }
        }
    }

    override fun channelInactive(ctx: ChannelHandlerContext) {
        ProxyFrontendHandler.closeOnFlush(inboundChannel)
    }

    override fun exceptionCaught(ctx: ChannelHandlerContext, cause: Throwable) {
        cause.printStackTrace()
        ProxyFrontendHandler.closeOnFlush(ctx.channel())
    }
}