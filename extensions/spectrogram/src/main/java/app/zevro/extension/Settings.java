package app.zevro.extension;

import android.content.Context;
import android.content.SharedPreferences;

final class Settings {
    private final SharedPreferences prefs;
    static final float LOWEST = 20, HIGHEST = 24000;
    float minHz, maxHz, seconds;
    int palette, floor, delay, size;
    boolean log;

    Settings(Context context) {
        prefs = context.getSharedPreferences("zevro_spectrogram_3", Context.MODE_PRIVATE);
        load();
    }

    private void load() {
        minHz = prefs.getFloat("minHz", LOWEST);
        maxHz = prefs.getFloat("maxHz", HIGHEST);
        seconds = prefs.getFloat("seconds", 8);
        palette = prefs.getInt("palette", 0);
        floor = prefs.getInt("floor", -80);
        delay = prefs.getInt("sync", 0);
        log = prefs.getBoolean("log", true);
        setSize(prefs.getInt("size", 4096));
    }

    void save() {
        prefs.edit().putFloat("minHz", minHz).putFloat("maxHz", maxHz).putFloat("seconds", seconds)
                .putInt("palette", palette).putInt("floor", floor).putInt("sync", delay)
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

    /** Half the sample rate, the highest pitch the audio can hold. */
    static float top() {
        return Analyzer.rate > 0 ? Analyzer.rate / 2f : HIGHEST;
    }

    void fullRange() {
        setRange(LOWEST, HIGHEST);
        save();
    }

    void setRange(float low, float high) {
        low = clamp(low, LOWEST, 20000);
        high = clamp(high, 100, HIGHEST);
        if (high - low < 100) return;
        minHz = low;
        maxHz = high;
    }

    static float clamp(float v, float low, float high) {
        return Math.max(low, Math.min(high, v));
    }
}
