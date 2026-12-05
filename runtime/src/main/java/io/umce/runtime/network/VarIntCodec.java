package io.umce.runtime.network;

/**
 * Table-driven VarInt and VarLong helpers on plain byte arrays, using the same wire format as
 * the Minecraft protocol (7 data bits per byte, low group first, high bit means "more").
 * Negative values use the full five (VarInt) or ten (VarLong) bytes.
 */
public final class VarIntCodec {
    /** Returned by {@link #readInt} when the buffer ends before the value does. */
    public static final long NEED_MORE = Long.MIN_VALUE;

    private static final byte[] INT_SIZE = new byte[33];
    private static final byte[] LONG_SIZE = new byte[65];

    static {
        for (int leadingZeros = 0; leadingZeros <= 32; leadingZeros++) {
            INT_SIZE[leadingZeros] = (byte) Math.max(1, (32 - leadingZeros + 6) / 7);
        }
        for (int leadingZeros = 0; leadingZeros <= 64; leadingZeros++) {
            LONG_SIZE[leadingZeros] = (byte) Math.max(1, (64 - leadingZeros + 6) / 7);
        }
    }

    private VarIntCodec() { }

    public static int sizeOf(int value) { return INT_SIZE[Integer.numberOfLeadingZeros(value)]; }

    public static int sizeOf(long value) { return LONG_SIZE[Long.numberOfLeadingZeros(value)]; }

    /** Writes the value and returns the offset after it. Nothing is written if it does not fit. */
    public static int write(byte[] buffer, int offset, int value) {
        int end = offset + sizeOf(value);
        if (offset < 0 || end > buffer.length) throw new IndexOutOfBoundsException("VarInt does not fit");
        while ((value & ~0x7F) != 0) {
            buffer[offset++] = (byte) ((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        buffer[offset] = (byte) value;
        return end;
    }

    /** Writes the value and returns the offset after it. Nothing is written if it does not fit. */
    public static int write(byte[] buffer, int offset, long value) {
        int end = offset + sizeOf(value);
        if (offset < 0 || end > buffer.length) throw new IndexOutOfBoundsException("VarLong does not fit");
        while ((value & ~0x7FL) != 0L) {
            buffer[offset++] = (byte) ((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        buffer[offset] = (byte) value;
        return end;
    }

    /**
     * Reads a VarInt from {@code [offset, limit)}. Returns {@link #NEED_MORE} if the data stops
     * mid-value, otherwise a packed result: use {@link #valueOf} and {@link #lengthOf}.
     *
     * @throws IllegalArgumentException if the value uses more than five bytes
     */
    public static long readInt(byte[] buffer, int offset, int limit) {
        int value = 0;
        for (int index = 0; index < 5; index++) {
            if (offset + index >= limit) return NEED_MORE;
            byte next = buffer[offset + index];
            value |= (next & 0x7F) << (7 * index);
            if ((next & 0x80) == 0) return ((long) (index + 1) << 32) | (value & 0xFFFFFFFFL);
        }
        throw new IllegalArgumentException("VarInt too big");
    }

    public static int valueOf(long packed) { return (int) packed; }

    public static int lengthOf(long packed) { return (int) (packed >>> 32); }
}
