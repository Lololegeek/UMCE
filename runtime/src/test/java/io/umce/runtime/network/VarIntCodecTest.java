package io.umce.runtime.network;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class VarIntCodecTest {
    /** The straightforward loop that the table replaces. */
    private static int loopSize(int value) {
        int size = 1;
        while ((value & ~0x7F) != 0) {
            size++;
            value >>>= 7;
        }
        return size;
    }

    private static int loopSize(long value) {
        int size = 1;
        while ((value & ~0x7FL) != 0L) {
            size++;
            value >>>= 7;
        }
        return size;
    }

    @Test
    void sizesMatchTheLoopAtEveryBoundary() {
        int[] samples = {0, 1, 127, 128, 16383, 16384, 2097151, 2097152, 268435455, 268435456,
                Integer.MAX_VALUE, -1, Integer.MIN_VALUE};
        for (int sample : samples) assertEquals(loopSize(sample), VarIntCodec.sizeOf(sample));
        long[] longs = {0L, 127L, 128L, (1L << 35) - 1, 1L << 35, (1L << 62), Long.MAX_VALUE, -1L, Long.MIN_VALUE};
        for (long sample : longs) assertEquals(loopSize(sample), VarIntCodec.sizeOf(sample));
        assertEquals(5, VarIntCodec.sizeOf(-1));
        assertEquals(10, VarIntCodec.sizeOf(-1L));
    }

    @Test
    void knownEncodingsMatchTheProtocolExamples() {
        byte[] buffer = new byte[10];
        assertEquals(1, VarIntCodec.write(buffer, 0, 0));
        assertEquals(0, buffer[0]);
        assertEquals(2, VarIntCodec.write(buffer, 0, 128));
        assertEquals((byte) 0x80, buffer[0]);
        assertEquals(0x01, buffer[1]);
        assertEquals(5, VarIntCodec.write(buffer, 0, -1));
        assertArrayEquals(new byte[] {(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, 0x0F},
                java.util.Arrays.copyOf(buffer, 5));
        assertEquals(10, VarIntCodec.write(buffer, 0, -1L));
        assertEquals(0x01, buffer[9]);
    }

    @Test
    void roundTripsRandomValuesAtArbitraryOffsets() {
        Random random = new Random(7);
        byte[] buffer = new byte[16];
        for (int step = 0; step < 100000; step++) {
            int value = random.nextInt() >> random.nextInt(32);
            int offset = random.nextInt(6);
            int end = VarIntCodec.write(buffer, offset, value);
            assertEquals(offset + loopSize(value), end);
            long packed = VarIntCodec.readInt(buffer, offset, end);
            assertEquals(value, VarIntCodec.valueOf(packed));
            assertEquals(end - offset, VarIntCodec.lengthOf(packed));
        }
    }

    @Test
    void reportsTruncatedInputAndRejectsOverlongValues() {
        byte[] buffer = new byte[10];
        int end = VarIntCodec.write(buffer, 0, 300);
        assertEquals(VarIntCodec.NEED_MORE, VarIntCodec.readInt(buffer, 0, end - 1));
        assertEquals(VarIntCodec.NEED_MORE, VarIntCodec.readInt(buffer, 0, 0));
        byte[] overlong = {(byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x01};
        assertThrows(IllegalArgumentException.class, () -> VarIntCodec.readInt(overlong, 0, overlong.length));
    }

    @Test
    void writeLeavesTheBufferUntouchedWhenItDoesNotFit() {
        byte[] buffer = new byte[3];
        assertThrows(IndexOutOfBoundsException.class, () -> VarIntCodec.write(buffer, 0, 1 << 28));
        assertThrows(IndexOutOfBoundsException.class, () -> VarIntCodec.write(buffer, 2, 128));
        for (byte value : buffer) assertEquals(0, value);
    }
}
