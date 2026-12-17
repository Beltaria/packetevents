package io.github.retrooper.packetevents.injector.handlers;

import com.github.retrooper.packetevents.PacketEvents;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Regression tests for the per-write pipeline copy in {@link PacketEventsEncoder#handleCompression}:
 * {@code ChannelPipeline#names()} copies the whole pipeline into a list, so it must not run on every
 * outgoing packet while no "compress" handler exists (network-compression-threshold=-1).
 */
class PacketEventsEncoderCompressionTest {

    /** Wraps a real pipeline and counts the calls that copy it (names / toMap / iterator). */
    private static final class Spy {
        final AtomicInteger copies = new AtomicInteger();
        final ChannelPipeline pipeline;
        final ChannelHandlerContext ctx;

        Spy(EmbeddedChannel channel) {
            ChannelPipeline real = channel.pipeline();
            InvocationHandler pipelineHandler = (proxy, method, args) -> {
                String n = method.getName();
                if (n.equals("names") || n.equals("toMap") || n.equals("iterator")) {
                    copies.incrementAndGet();
                }
                return invoke(real, method, args);
            };
            this.pipeline = (ChannelPipeline) Proxy.newProxyInstance(
                    ChannelPipeline.class.getClassLoader(), new Class<?>[]{ChannelPipeline.class}, pipelineHandler);
            ChannelHandlerContext realCtx = real.firstContext();
            InvocationHandler ctxHandler = (proxy, method, args) ->
                    method.getName().equals("pipeline") ? pipeline : invoke(realCtx, method, args);
            this.ctx = (ChannelHandlerContext) Proxy.newProxyInstance(
                    ChannelHandlerContext.class.getClassLoader(), new Class<?>[]{ChannelHandlerContext.class}, ctxHandler);
        }

        private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(target, args);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }

    private static String savedEncoderName;

    @org.junit.jupiter.api.BeforeAll
    static void setEncoderName() {
        // null until PacketEvents is initialised, which a unit test does not do
        savedEncoderName = PacketEvents.ENCODER_NAME;
        PacketEvents.ENCODER_NAME = "packetevents_encoder_test";
    }

    @org.junit.jupiter.api.AfterAll
    static void restoreEncoderName() {
        PacketEvents.ENCODER_NAME = savedEncoderName;
    }

    private static EmbeddedChannel channelWith(String... names) {
        EmbeddedChannel channel = new EmbeddedChannel();
        for (String name : names) {
            ChannelHandler handler = name.equals(PacketEvents.ENCODER_NAME)
                    ? new ChannelOutboundHandlerAdapter() : new ChannelInboundHandlerAdapter();
            channel.pipeline().addLast(name, handler);
        }
        return channel;
    }

    @Test
    void noCompressHandlerNeverCopiesThePipeline() throws Exception {
        EmbeddedChannel channel = channelWith(PacketEvents.ENCODER_NAME);
        Spy spy = new Spy(channel);
        PacketEventsEncoder encoder = new PacketEventsEncoder((com.github.retrooper.packetevents.protocol.player.User) null);
        ByteBuf buf = Unpooled.buffer();
        for (int i = 0; i < 1000; i++) {
            assertFalse(encoder.handleCompression(spy.ctx, buf));
        }
        assertEquals(0, spy.copies.get(), "pipeline copied while there is no compress handler");
        buf.release();
        channel.finishAndReleaseAll();
    }

    @Test
    void compressHandlerBeforeEncoderIsHandledOnceWithoutRelocation() throws Exception {
        EmbeddedChannel channel = channelWith("compress", PacketEvents.ENCODER_NAME);
        Spy spy = new Spy(channel);
        PacketEventsEncoder encoder = new PacketEventsEncoder((com.github.retrooper.packetevents.protocol.player.User) null);
        ByteBuf buf = Unpooled.buffer();
        // compress is already before our encoder: nothing to relocate, but compression is now "handled"
        assertFalse(encoder.handleCompression(spy.ctx, buf));
        int afterFirst = spy.copies.get();
        assertEquals(true, afterFirst > 0, "names() must still be used once the compress handler exists");
        for (int i = 0; i < 100; i++) {
            assertFalse(encoder.handleCompression(spy.ctx, buf));
        }
        assertEquals(afterFirst, spy.copies.get(), "handled compression must stop probing the pipeline");
        buf.release();
        channel.finishAndReleaseAll();
    }

    @Test
    void compressHandlerAfterEncoderIsStillDetected() throws Exception {
        // ENCODER first, compress after: relocation path. It needs a decoder and a real decompressor, which
        // this unit test does not set up, so only check that the handler is detected (it is past the early
        // return) by observing that the pipeline gets inspected.
        EmbeddedChannel channel = channelWith(PacketEvents.ENCODER_NAME, "compress");
        Spy spy = new Spy(channel);
        PacketEventsEncoder encoder = new PacketEventsEncoder((com.github.retrooper.packetevents.protocol.player.User) null);
        ByteBuf buf = Unpooled.buffer();
        try {
            encoder.handleCompression(spy.ctx, buf);
        } catch (Exception expectedFromMissingDecompressor) {
            // relocation needs "decompress"; reaching it proves the compress handler was found
        }
        assertEquals(true, spy.copies.get() > 0);
        buf.release();
        channel.finishAndReleaseAll();
    }
}
