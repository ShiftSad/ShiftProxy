package dev.shiftsad.proxy.proxy

import dev.shiftsad.proxy.repository.PortMappingRepository
import io.netty.bootstrap.Bootstrap
import io.netty.buffer.ByteBuf
import io.netty.buffer.Unpooled
import io.netty.channel.*
import io.netty.channel.socket.SocketChannel
import io.netty.channel.socket.nio.NioSocketChannel
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetSocketAddress

class ProxyFrontendHandler : ChannelHandlerAdapter(), KoinComponent {

    @Volatile
    private var outboundChannel: Channel? = null

    private val portMappingRepository: PortMappingRepository by inject()

    override fun channelActive(ctx: ChannelHandlerContext) {
        val inboundChannel = ctx.channel()
        val inboundPort = (inboundChannel.localAddress() as InetSocketAddress).port

        val target = portMappingRepository.getMapping(inboundPort)
        if (target == null) {
            inboundChannel.close()
            return
        }


        val b = Bootstrap()
        b.group(inboundChannel.eventLoop())
            .channel(NioSocketChannel::class.java)
            .option(ChannelOption.AUTO_READ, false)
            .handler(object : ChannelInitializer<SocketChannel>() {
                override fun initChannel(ch: SocketChannel) {
                    ch.pipeline().addLast(ProxyBackendHandler(inboundChannel))
                }
            })

        val f = b.connect(target.hostString, target.port)
        outboundChannel = f.channel()
        f.addListener { future ->
            if (!future.isSuccess) {
                inboundChannel.close()
                return@addListener
            }

            // Build and send PROXY protocol v1 header
            val src = inboundChannel.remoteAddress() as? InetSocketAddress
            val dst = inboundChannel.localAddress() as? InetSocketAddress
            val headerBuf = buildProxyV2Header(src, dst)

            outboundChannel!!.writeAndFlush(headerBuf).addListener { hf ->
                if (hf.isSuccess) {
                    inboundChannel.read()
                } else {
                    inboundChannel.close()
                }
            }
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

        private fun buildProxyV2Header(
            src: InetSocketAddress?,
            dst: InetSocketAddress?
        ): ByteBuf {
            val buf = Unpooled.buffer()

            // Signature
            buf.writeBytes(
                byteArrayOf(
                    0x0D, 0x0A, 0x0D, 0x0A,
                    0x00, 0x0D, 0x0A, 0x51,
                    0x55, 0x49, 0x54, 0x0A
                )
            )

            if (src == null || dst == null) {
                // Version 2, LOCAL command, UNSPEC
                buf.writeByte(0x20) // version=2, command=LOCAL
                buf.writeByte(0x00) // UNSPEC
                buf.writeShort(0)   // length = 0
                return buf
            }

            val srcAddr = src.address
            val dstAddr = dst.address

            when (srcAddr) {
                is Inet4Address if dstAddr is Inet4Address -> {
                    buf.writeByte(0x21) // version=2, command=PROXY
                    buf.writeByte(0x11) // TCP over IPv4
                    buf.writeShort(12)  // 4+4+2+2 = 12 bytes

                    buf.writeBytes(srcAddr.address)
                    buf.writeBytes(dstAddr.address)
                    buf.writeShort(src.port)
                    buf.writeShort(dst.port)
                }

                is Inet6Address if dstAddr is Inet6Address -> {
                    buf.writeByte(0x21) // version=2, command=PROXY
                    buf.writeByte(0x21) // TCP over IPv6
                    buf.writeShort(36)  // 16+16+2+2 = 36 bytes

                    buf.writeBytes(srcAddr.address)
                    buf.writeBytes(dstAddr.address)
                    buf.writeShort(src.port)
                    buf.writeShort(dst.port)
                }

                else -> {
                    buf.writeByte(0x20) // version=2, LOCAL
                    buf.writeByte(0x00) // UNSPEC
                    buf.writeShort(0)
                }
            }

            return buf
        }
    }
}