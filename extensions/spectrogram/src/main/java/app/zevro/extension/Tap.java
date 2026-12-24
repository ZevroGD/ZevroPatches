package app.zevro.extension;

import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.util.Log;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.WeakHashMap;

/** Stands in for AudioTrack.write: writes first, then copies what was accepted. */
@SuppressWarnings("unused")
public final class Tap {
    private static final String TAG = "ZevroSpectrogram";

    /** Frames written per track since its last flush or stop. Counted even while closed, it is cheap. */
    private static final Map<AudioTrack, long[]> written = new WeakHashMap<>();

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
            if (n > 0) {
                int ch = t.getChannelCount();
                if (count(t, n / ch)) {
                    for (int i = off; i + ch <= off + n; i += ch) {
                        float sum = 0;
                        for (int c = 0; c < ch; c++) sum += d[i + c];
                        Analyzer.add(sum / ch, t.getSampleRate());
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not read audio", e);
        }
        return n;
    }

    public static void flush(AudioTrack t) {
        t.flush();
        forget(t);
    }

    public static void stop(AudioTrack t) {
        t.stop();
        forget(t);
    }

    private static void forget(AudioTrack t) {
        synchronized (written) {
            written.remove(t);
        }
        Analyzer.dropUnheard();
    }

    /** Counts the frames and, while the page is open, tells the analyzer when they will be heard. */
    private static boolean count(AudioTrack t, int frames) {
        long total;
        synchronized (written) {
            long[] entry = written.get(t);
            if (entry == null) written.put(t, entry = new long[1]);
            total = entry[0] += frames;
        }
        if (!Analyzer.enabled) return false;

        int rate = t.getSampleRate();
        long nanos = System.nanoTime();
        AudioTimestamp stamp = new AudioTimestamp();
        double heard;
        // A recent timestamp includes the output latency, the playback position does not.
        if (t.getTimestamp(stamp) && nanos - stamp.nanoTime < 1_000_000_000L) {
            heard = stamp.framePosition + (nanos - stamp.nanoTime) * 1e-9 * rate;
        } else {
            heard = t.getPlaybackHeadPosition() & 0xffffffffL;
        }
        double queued = (total - heard) / rate;
        if (queued < 0 || queued > 3) queued = 0.2;
        Analyzer.begin(System.currentTimeMillis() + (queued - (double) frames / rate) * 1000);
        return true;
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
            if (!count(t, n / ch)) return;
            for (int i = off; i + ch <= off + n; i += ch) {
                float sum = 0;
                for (int c = 0; c < ch; c++) sum += d[i + c] / 32768f;
                Analyzer.add(sum / ch, t.getSampleRate());
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not read audio", e);
        }
    }

    private static void feed(AudioTrack t, ByteBuffer b) {
        try {
            int encoding = t.getAudioFormat();
            int ch = t.getChannelCount();
            int width = encoding == 2 ? 2 : encoding == 4 || encoding == 22 ? 4 : encoding == 21 ? 3 : 0;
            if (width == 0) return; // compressed or 8-bit
            if (!count(t, b.remaining() / (width * ch))) return;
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
        } catch (Exception e) {
            Log.w(TAG, "Could not read audio", e);
        }
    }
}
