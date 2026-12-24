package app.zevro.extension;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/** Live scrolling spectrogram. Pinch to zoom, drag to move the frequency range, long press for settings. */
final class SpectrogramView extends View {
    private static final int W = 360, H = 256;
    private final Bitmap bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    private final int[] pixels = new int[W * H];
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect target = new Rect();
    private final SharedPreferences prefs;
    private final ScaleGestureDetector scale;
    private final GestureDetector gesture;

    private float minHz, maxHz, seconds;
    private int palette, floor, height, position, opacity, delay, size;
    private boolean log;

    SpectrogramView(Context context) {
        super(context);
        prefs = context.getSharedPreferences("zevro_spectrogram", Context.MODE_PRIVATE);
        load();
        text.setColor(Color.WHITE);
        text.setTextSize(10 * getResources().getDisplayMetrics().density);
        text.setShadowLayer(3, 0, 0, Color.BLACK);

        scale = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                // Horizontal spread zooms time, vertical spread zooms frequency.
                float x = d.getCurrentSpanX() / Math.max(1, d.getPreviousSpanX());
                float y = d.getCurrentSpanY() / Math.max(1, d.getPreviousSpanY());
                if (Math.abs(x - 1) > Math.abs(y - 1)) {
                    seconds = clamp(seconds / x, 2, 30);
                } else {
                    float middle = hzAt(0.5f);
                    float low = middle - (middle - minHz) / y;
                    float high = middle + (maxHz - middle) / y;
                    setRange(low, high);
                }
                return true;
            }
        });
        gesture = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                float shift = -dy / Math.max(1, getHeight());
                float low = hzAt(shift), high = hzAt(1 + shift);
                if (low >= 20 && high <= 22000) setRange(low, high);
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                showSettings();
            }
        });
    }

    private void load() {
        minHz = prefs.getFloat("minHz", 40);
        maxHz = prefs.getFloat("maxHz", 16000);
        seconds = prefs.getFloat("seconds", 8);
        palette = prefs.getInt("palette", 0);
        floor = prefs.getInt("floor", -90);
        height = prefs.getInt("height", 220);
        position = prefs.getInt("position", 0);
        opacity = prefs.getInt("opacity", 90);
        delay = prefs.getInt("delay", 200);
        log = prefs.getBoolean("log", true);
        size = prefs.getInt("size", 2048);
        Analyzer.fftSize = size;
        Analyzer.hop = size / 2;
    }

    private void save() {
        prefs.edit().putFloat("minHz", minHz).putFloat("maxHz", maxHz).putFloat("seconds", seconds)
                .putInt("palette", palette).putInt("floor", floor).putInt("height", height)
                .putInt("position", position).putInt("opacity", opacity).putInt("delay", delay)
                .putBoolean("log", log).putInt("size", size).apply();
    }

    void applyLayout() {
        ViewGroup.LayoutParams params = getLayoutParams();
        if (!(params instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams frame = (FrameLayout.LayoutParams) params;
        frame.height = (int) (height * getResources().getDisplayMetrics().density);
        frame.gravity = position == 0 ? 48 : position == 1 ? 16 : 80; // top, center, bottom
        frame.topMargin = position == 0 ? frame.height / 3 : 0;
        frame.bottomMargin = position == 2 ? frame.height / 2 : 0;
        setLayoutParams(frame);
        setAlpha(opacity / 100f);
    }

    private static float clamp(float v, float low, float high) {
        return Math.max(low, Math.min(high, v));
    }

    private void setRange(float low, float high) {
        low = clamp(low, 20, 21000);
        high = clamp(high, 100, 22000);
        if (high - low < 200) return;
        minHz = low;
        maxHz = high;
    }

    /** Frequency at a height fraction, 0 being the bottom. */
    private float hzAt(float f) {
        return log ? (float) (minHz * Math.pow(maxHz / minHz, f)) : minHz + (maxHz - minHz) * f;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        scale.onTouchEvent(e);
        if (!scale.isInProgress() && e.getPointerCount() == 1) gesture.onTouchEvent(e);
        if (e.getAction() == MotionEvent.ACTION_UP) save();
        return true;
    }

    private int color(float v) {
        if (palette == 1) { // grayscale
            int g = (int) (v * 255);
            return Color.rgb(g, g, g);
        }
        if (palette == 2) { // like the classic blue to yellow plots
            return Color.rgb((int) (255 * v * v), (int) (80 + 150 * v), (int) (220 - 180 * v));
        }
        // heat: black, purple, orange, yellow
        return Color.rgb((int) (255 * Math.min(1, v * 1.6f)),
                (int) (255 * Math.max(0, v * 1.8f - 0.8f)),
                (int) (255 * Math.max(0, v < 0.5f ? v * 1.2f : 1.2f - v * 1.8f)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int count = Analyzer.count, rate = Analyzer.rate;
        long now = System.currentTimeMillis() - delay;
        int[] colors = new int[256];
        for (int i = 0; i < 256; i++) colors[i] = color(i / 255f);
        java.util.Arrays.fill(pixels, colors[0]);

        int newest = count - 1;
        int oldest = Math.max(0, count - Analyzer.COLUMNS + 1);
        for (int x = W - 1; x >= 0 && rate > 0; x--) {
            long time = now - (long) ((W - 1 - x) * seconds * 1000 / W);
            while (newest >= oldest && Analyzer.times[newest % Analyzer.COLUMNS] > time) newest--;
            if (newest < oldest) break;
            int slot = newest % Analyzer.COLUMNS;
            float[] column = Analyzer.history[slot];
            if (column == null || time - Analyzer.times[slot] > 200) continue;
            float binsPerHz = column.length * 2f / rate;
            for (int y = 0; y < H; y++) {
                int from = (int) (hzAt((float) y / H) * binsPerHz);
                int to = (int) (hzAt((float) (y + 1) / H) * binsPerHz);
                if (from >= column.length) break;
                float db = column[from];
                for (int i = from + 1; i < to && i < column.length; i++) db = Math.max(db, column[i]);
                int level = (int) (clamp((db - floor) / -floor, 0, 1) * 255);
                pixels[(H - 1 - y) * W + x] = colors[level];
            }
        }
        bitmap.setPixels(pixels, 0, W, 0, 0, W, H);
        target.set(0, 0, getWidth(), getHeight());
        canvas.drawBitmap(bitmap, null, target, null);

        float line = text.getTextSize();
        canvas.drawText(label(maxHz), 4, line, text);
        canvas.drawText(label(hzAt(0.5f)), 4, getHeight() / 2f, text);
        canvas.drawText(label(minHz), 4, getHeight() - 4, text);
        String status = count == 0 ? "Waiting for audio. Play or restart a song."
                : rate + " Hz, " + (int) seconds + " s";
        canvas.drawText(status, getWidth() - text.measureText(status) - 4, line, text);
        postInvalidateDelayed(33);
    }

    private static String label(float hz) {
        return hz >= 1000 ? Math.round(hz / 100) / 10f + " kHz" : (int) hz + " Hz";
    }

    private void showSettings() {
        String[] items = {
                "Colors: " + new String[]{"Heat", "Grayscale", "Blue-yellow"}[palette],
                "Scale: " + (log ? "Logarithmic" : "Linear"),
                "FFT size: " + size,
                "Sensitivity floor: " + floor + " dB",
                "Height: " + height + " dp",
                "Position: " + new String[]{"Top", "Middle", "Bottom"}[position],
                "Opacity: " + opacity + " %",
                "Sync delay: " + delay + " ms",
                "Reset all",
        };
        new AlertDialog.Builder(getContext())
                .setTitle("Spectrogram (tap to change)")
                .setItems(items, (dialog, which) -> {
                    if (which == 0) palette = (palette + 1) % 3;
                    else if (which == 1) log = !log;
                    else if (which == 2) size = size >= 8192 ? 512 : size * 2;
                    else if (which == 3) floor = floor <= -110 ? -50 : floor - 10;
                    else if (which == 4) height = height >= 500 ? 100 : height + 80;
                    else if (which == 5) position = (position + 1) % 3;
                    else if (which == 6) opacity = opacity <= 30 ? 100 : opacity - 10;
                    else if (which == 7) delay = delay >= 800 ? 0 : delay + 100;
                    if (which == 8) prefs.edit().clear().apply();
                    else save();
                    load();
                    applyLayout();
                    showSettings();
                })
                .setPositiveButton("Done", null)
                .show();
    }
}
