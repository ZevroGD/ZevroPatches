package app.zevro.extension;

import android.media.AudioTrack;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Stands in for AudioTrack.write: writes first, then copies what was accepted. */
@SuppressWarnings("unused")
public final class Tap {
    public static int write(AudioTrack t, byte[] d, int off, int len) {
        int n = t.write(d, off, len);
        if (n > 0) feed(t, ByteBuffer.wrap(d, off, n));
        return n;
    }

    public static int write(AudioTrack t, byte[] d, int off, int len, int mode) {
        int n = t.write(d, off, len, mode);
        if (n > 0) feed(t, ByteBuffer.wrap(d, off, n));
        return n;
    }

    public static int write(AudioTrack t, short[] d, int off, int len) {
        int n = t.write(d, off, len);
        if (n > 0) feed(t, d, off, n);
        return n;
    }

    public static int write(AudioTrack t, short[] d, int off, int len, int mode) {
        int n = t.write(d, off, len, mode);
        if (n > 0) feed(t, d, off, n);
        return n;
    }

    public static int write(AudioTrack t, float[] d, int off, int len, int mode) {
        int n = t.write(d, off, len, mode);
        try {
            int ch = t.getChannelCount();
            for (int i = off; i + ch <= off + n; i += ch) {
                float sum = 0;
                for (int c = 0; c < ch; c++) sum += d[i + c];
                Analyzer.add(sum / ch, t.getSampleRate());
            }
        } catch (Exception ignored) {
        }
        return n;
    }

    public static int write(AudioTrack t, ByteBuffer d, int size, int mode) {
        int start = d.position();
        ByteBuffer copy = d.duplicate();
        int n = t.write(d, size, mode);
        if (n > 0) {
            copy.limit(start + n);
            feed(t, copy);
        }
        return n;
    }

    public static int write(AudioTrack t, ByteBuffer d, int size, int mode, long timestamp) {
        int start = d.position();
        ByteBuffer copy = d.duplicate();
        int n = t.write(d, size, mode, timestamp);
        if (n > 0) {
            // With AV sync headers the position can move by less than n.
            copy.limit(Math.min(copy.capacity(), start + n));
            feed(t, copy);
        }
        return n;
    }

    private static void feed(AudioTrack t, short[] d, int off, int n) {
        try {
            int ch = t.getChannelCount();
            for (int i = off; i + ch <= off + n; i += ch) {
                float sum = 0;
                for (int c = 0; c < ch; c++) sum += d[i + c] / 32768f;
                Analyzer.add(sum / ch, t.getSampleRate());
            }
        } catch (Exception ignored) {
        }
    }

    private static void feed(AudioTrack t, ByteBuffer b) {
        try {
            int encoding = t.getAudioFormat();
            int ch = t.getChannelCount();
            int width = encoding == 2 ? 2 : encoding == 4 || encoding == 22 ? 4 : encoding == 21 ? 3 : 0;
            if (width == 0) return; // compressed or 8-bit
            b.order(ByteOrder.LITTLE_ENDIAN);
            while (b.remaining() >= width * ch) {
                float sum = 0;
                for (int c = 0; c < ch; c++) {
                    if (encoding == 2) sum += b.getShort() / 32768f;
                    else if (encoding == 4) sum += b.getFloat();
                    else if (encoding == 22) sum += b.getInt() / 2147483648f;
                    else {
                        int v = (b.get() & 255) | (b.get() & 255) << 8 | b.get() << 16;
                        sum += v / 8388608f;
                    }
                }
                Analyzer.add(sum / ch, t.getSampleRate());
            }
        } catch (Exception ignored) {
        }
    }
}
