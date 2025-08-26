package dev.shiftsad.proxy.proxy

import dev.shiftsad.proxy.controller.RedisController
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
import io.netty.util.ReferenceCountUtil

class ProxyFrontendHandler : ChannelInboundHandlerAdapter(), KoinComponent {

    @Volatile
    private var outboundChannel: Channel? = null

    private val redisController: RedisController by inject()

    private var handshakeBuffer: ByteBuf = Unpooled.buffer()
    private var routed = false

    override fun channelActive(ctx: ChannelHandlerContext) {
        ctx.read()
    }

    override fun channelRead(ctx: ChannelHandlerContext, msg: Any) {
        val inboundChannel = ctx.channel()

        if (!routed) {
            val buf = msg as ByteBuf
            try {
                handshakeBuffer.writeBytes(buf)

                val hostname = tryExtractHostname(handshakeBuffer)
                if (hostname == null) {
                    // Need more data
                    inboundChannel.read()
                    return
                }

                val cleanHost = sanitizeHostname(hostname)
                val target = redisController.resolveDomain(cleanHost)
                if (target == null) {
                    // Unknown domain
                    releaseHandshake()
                    closeOnFlush(inboundChannel)
                    return
                }

                // Connect to backend now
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
                        releaseHandshake()
                        closeOnFlush(inboundChannel)
                        return@addListener
                    }

                    val src = inboundChannel.remoteAddress() as? InetSocketAddress
                    val dst = inboundChannel.localAddress() as? InetSocketAddress
                    val headerBuf = buildProxyV2Header(src, dst)

                    // Send PROXY header, then the buffered handshake, then continue streaming
                    outboundChannel!!.write(headerBuf)
                    outboundChannel!!.writeAndFlush(handshakeBuffer.copy()).addListener { hf ->
                        if (hf.isSuccess) {
                            routed = true
                            releaseHandshake()
                            inboundChannel.read()
                        } else {
                            releaseHandshake()
                            closeOnFlush(inboundChannel)
                        }
                    }
                }
            } finally {
                buf.release()
            }
            return
        }

        // Normal piping after routing
        outboundChannel?.takeIf { it.isActive }?.writeAndFlush(msg)?.addListener { future ->
            if (future.isSuccess) ctx.channel().read() else ctx.channel().close()
        } ?: run { ReferenceCountUtil.release(msg); ctx.channel().close() }
    }

    override fun channelInactive(ctx: ChannelHandlerContext) {
        releaseHandshake()
        outboundChannel?.let { closeOnFlush(it) }
    }

    override fun exceptionCaught(ctx: ChannelHandlerContext, cause: Throwable) {
        cause.printStackTrace()
        releaseHandshake()
        closeOnFlush(ctx.channel())
    }

    private fun releaseHandshake() {
        try {
            if (handshakeBuffer.refCnt() > 0) handshakeBuffer.release()
        } catch (_: Throwable) { }
        handshakeBuffer = Unpooled.EMPTY_BUFFER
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
                buf.writeByte(0x20) // version=2, LOCAL
                buf.writeByte(0x00) // UNSPEC
                buf.writeShort(0)
                return buf
            }

            val srcAddr = src.address
            val dstAddr = dst.address

            when {
                srcAddr is Inet4Address && dstAddr is Inet4Address -> {
                    buf.writeByte(0x21) // version=2, PROXY
                    buf.writeByte(0x11) // TCP over IPv4
                    buf.writeShort(12)

                    buf.writeBytes(srcAddr.address)
                    buf.writeBytes(dstAddr.address)
                    buf.writeShort(src.port)
                    buf.writeShort(dst.port)
                }

                srcAddr is Inet6Address && dstAddr is Inet6Address -> {
                    buf.writeByte(0x21) // version=2, PROXY
                    buf.writeByte(0x21) // TCP over IPv6
                    buf.writeShort(36)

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

        private fun sanitizeHostname(hostname: String): String {
            val h = hostname.substringBefore('\u0000') // drop extra data if present
            return h.trimEnd('.').lowercase()
        }

        private fun tryExtractHostname(buf: ByteBuf): String? {
            val startIdx = buf.readerIndex()
            try {
                // Total packet length (VarInt)
                val packetLength = readVarInt(buf) ?: return null
                if (buf.readableBytes() < packetLength) {
                    // Not enough bytes for the whole packet
                    return null
                }
                val packetId = readVarInt(buf) ?: return null
                if (packetId != 0x00) {
                    // Not a handshake packet; we still try to proceed but reject
                    return null
                }
                // protocol version
                readVarInt(buf) ?: return null
                // server address string
                val addrLen = readVarInt(buf) ?: return null
                if (buf.readableBytes() < addrLen) return null
                val bytes = ByteArray(addrLen)
                buf.readBytes(bytes)
                val serverAddress = String(bytes, Charsets.UTF_8)
                // port (2 bytes)
                if (buf.readableBytes() < 2) return null
                buf.readUnsignedShort()
                // next state
                readVarInt(buf) ?: return null

                return serverAddress
            } catch (_: IndexOutOfBoundsException) {
                return null
            } finally {
                buf.readerIndex(startIdx)
            }
        }

        private fun readVarInt(buf: ByteBuf): Int? {
            var numRead = 0
            var result = 0
            var read: Int
            while (true) {
                if (!buf.isReadable) return null
                read = buf.readByte().toInt()
                val value = read and 0x7F
                result = result or (value shl (7 * numRead))

                numRead++
                if (numRead > 5) return null
                if (read and 0x80 == 0) break
            }
            return result
        }
    }
}