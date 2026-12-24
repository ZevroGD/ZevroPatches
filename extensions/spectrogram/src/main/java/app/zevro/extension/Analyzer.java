package app.zevro.extension;

/** Turns samples into dB columns, kept in a ring buffer. */
final class Analyzer {
    static final int COLUMNS = 1500;
    static final float[][] history = new float[COLUMNS][];
    static final long[] times = new long[COLUMNS];
    static volatile int count;
    static volatile int rate;
    static volatile int fftSize = 2048;
    static volatile int hop = 1024;
    static volatile boolean enabled;

    private static float[] ring = new float[2048];
    private static int position, pending;
    private static long clock;

    static synchronized void add(float sample, int sampleRate) {
        if (!enabled) return;
        if (ring.length != fftSize) {
            ring = new float[fftSize];
            position = 0;
        }
        rate = sampleRate;
        ring[position] = sample;
        position = (position + 1) % ring.length;
        if (++pending < hop) return;
        pending = 0;

        // Audio arrives in bursts, so space the columns by audio time, not arrival time.
        long now = System.currentTimeMillis();
        clock += hop * 1000L / sampleRate;
        if (clock < now - 100 || clock > now + 3000) clock = now;

        int n = ring.length;
        float[] re = new float[n], im = new float[n];
        for (int i = 0; i < n; i++) {
            double window = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (n - 1));
            re[i] = (float) (ring[(position + i) % n] * window);
        }
        fft(re, im);
        float[] db = new float[n / 2];
        for (int i = 0; i < n / 2; i++) {
            double magnitude = Math.hypot(re[i], im[i]) * 4 / n;
            db[i] = (float) (20 * Math.log10(magnitude + 1e-9));
        }
        int slot = count % COLUMNS;
        history[slot] = db;
        times[slot] = clock;
        count++;
    }

    private static void fft(float[] re, float[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j |= bit;
            if (i < j) {
                float t = re[i];
                re[i] = re[j];
                re[j] = t;
            }
        }
        for (int size = 2; size <= n; size <<= 1) {
            double angle = -2 * Math.PI / size;
            float stepRe = (float) Math.cos(angle), stepIm = (float) Math.sin(angle);
            for (int start = 0; start < n; start += size) {
                float wr = 1, wi = 0;
                for (int k = start; k < start + size / 2; k++) {
                    int m = k + size / 2;
                    float xr = re[m] * wr - im[m] * wi, xi = re[m] * wi + im[m] * wr;
                    re[m] = re[k] - xr;
                    im[m] = im[k] - xi;
                    re[k] += xr;
                    im[k] += xi;
                    float next = wr * stepRe - wi * stepIm;
                    wi = wr * stepIm + wi * stepRe;
                    wr = next;
                }
            }
        }
    }
}
