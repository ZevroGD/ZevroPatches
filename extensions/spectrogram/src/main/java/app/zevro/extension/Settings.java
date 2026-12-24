package app.zevro.extension;

import android.content.Context;
import android.content.SharedPreferences;

final class Settings {
    private final SharedPreferences prefs;
    float minHz, maxHz, seconds;
    int palette, floor, delay, size;
    boolean log;

    Settings(Context context) {
        prefs = context.getSharedPreferences("zevro_spectrogram_2", Context.MODE_PRIVATE);
        load();
    }

    private void load() {
        minHz = prefs.getFloat("minHz", 40);
        maxHz = prefs.getFloat("maxHz", 16000);
        seconds = prefs.getFloat("seconds", 8);
        palette = prefs.getInt("palette", 0);
        floor = prefs.getInt("floor", -80);
        delay = prefs.getInt("delay", 200);
        log = prefs.getBoolean("log", true);
        setSize(prefs.getInt("size", 4096));
    }

    void save() {
        prefs.edit().putFloat("minHz", minHz).putFloat("maxHz", maxHz).putFloat("seconds", seconds)
                .putInt("palette", palette).putInt("floor", floor).putInt("delay", delay)
                .putBoolean("log", log).putInt("size", size).apply();
    }

    void reset() {
        prefs.edit().clear().apply();
        load();
    }

    void setSize(int value) {
        size = value;
        Analyzer.fftSize = value;
        Analyzer.hop = Math.max(256, value / 8);
    }

    /** 0: everything, 1: bass, 2: voice. */
    void preset(int which) {
        setRange(which == 0 ? 40 : which == 1 ? 30 : 150, which == 0 ? 16000 : which == 1 ? 400 : 5000);
        save();
    }

    void setRange(float low, float high) {
        low = clamp(low, 20, 20000);
        high = clamp(high, 100, 22000);
        if (high / low < 1.5f) return;
        minHz = low;
        maxHz = high;
    }

    static float clamp(float v, float low, float high) {
        return Math.max(low, Math.min(high, v));
    }
}
