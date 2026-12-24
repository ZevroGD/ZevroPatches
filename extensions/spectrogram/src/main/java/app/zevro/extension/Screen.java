package app.zevro.extension;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** Full screen page: title bar, spectrogram, and either the controls or the settings below. */
final class Screen {
    private final Activity activity;
    private final Settings settings;
    private final LinearLayout bottom;
    private boolean showingSettings;
    private ScrollView scroll;

    private Screen(Activity activity) {
        this.activity = activity;
        settings = new Settings(activity);
        bottom = column();
    }

    static void open(Activity activity) {
        new Screen(activity).show();
    }

    private void show() {
        Dialog dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);
        LinearLayout root = column();
        root.setBackgroundColor(Color.BLACK);
        root.setFitsSystemWindows(true);

        LinearLayout bar = row();
        bar.setPadding(dp(8), dp(4), dp(8), dp(4));
        bar.addView(icon(Icon.DOWN, "Close", v -> dialog.dismiss()), new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView heading = new TextView(activity);
        heading.setText("Spectrogram");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(17);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heading.setGravity(Gravity.CENTER);
        bar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(icon(Icon.SLIDERS, "Settings", v -> {
            showingSettings = !showingSettings;
            fillBottom();
        }), new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(bar);

        LinearLayout.LayoutParams picture = new LinearLayout.LayoutParams(-1, 0, 1);
        picture.setMargins(dp(12), 0, dp(12), dp(8));
        root.addView(new SpectrogramView(activity, settings), picture);

        scroll = new ScrollView(activity);
        bottom.setPadding(dp(16), 0, dp(16), dp(12));
        scroll.addView(bottom);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        fillBottom();

        dialog.setContentView(root);
        dialog.setOnDismissListener(d -> {
            Analyzer.stop();
            settings.save();
        });
        Analyzer.enabled = true;
        dialog.show();
        dialog.getWindow().setLayout(-1, -1);
    }

    private void fillBottom() {
        bottom.removeAllViews();
        // The settings are longer than the controls, so they get a fixed height and scroll.
        ViewGroup.LayoutParams params = scroll.getLayoutParams();
        params.height = showingSettings
                ? (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.42f) : -2;
        scroll.setLayoutParams(params);
        if (showingSettings) fillSettings();
        else fillControls();
    }

    private void fillControls() {
        LinearLayout presets = row();
        String[] names = {"Everything", "Bass", "Voice"};
        float[][] ranges = {{40, 16000}, {30, 400}, {150, 5000}};
        for (int i = 0; i < names.length; i++) {
            int which = i;
            boolean selected = settings.minHz == ranges[i][0] && settings.maxHz == ranges[i][1];
            addChip(presets, chip(names[i], selected, v -> {
                settings.preset(which);
                fillBottom();
            }));
        }
        bottom.addView(presets);
        slider(p -> "Time on screen  \u00b7  " + (p + 2) + " s", 28, Math.round(settings.seconds) - 2,
                p -> settings.seconds = p + 2);

        AudioManager audio = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        LinearLayout media = row();
        media.setGravity(Gravity.CENTER);
        media.addView(icon(Icon.PREVIOUS, "Previous", v -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)),
                new LinearLayout.LayoutParams(dp(64), dp(64)));

        Icon state = new Icon(audio.isMusicActive() ? Icon.PAUSE : Icon.PLAY, Color.BLACK);
        ImageView play = icon(Icon.PLAY, "Play or pause", v -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        play.setImageDrawable(state);
        play.setBackground(rounded(Color.WHITE, 36));
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(dp(68), dp(68));
        middle.setMargins(dp(32), dp(4), dp(32), 0);
        media.addView(play, middle);
        // Playback can also change from a headset or the end of a song.
        play.post(new Runnable() {
            @Override
            public void run() {
                if (!play.isAttachedToWindow()) return;
                state.type = audio.isMusicActive() ? Icon.PAUSE : Icon.PLAY;
                state.invalidateSelf();
                play.postDelayed(this, 300);
            }
        });

        media.addView(icon(Icon.NEXT, "Next", v -> key(KeyEvent.KEYCODE_MEDIA_NEXT)),
                new LinearLayout.LayoutParams(dp(64), dp(64)));
        bottom.addView(media);
    }

    private void fillSettings() {
        choice("Colors", new String[]{"Fire", "Gray", "Blue-yellow"}, settings.palette,
                i -> settings.palette = i);
        choice("Pitch spacing (musical gives bass more room)", new String[]{"Musical", "Even"},
                settings.log ? 0 : 1, i -> settings.log = i == 0);
        int[] sizes = {1024, 4096, 8192};
        choice("Detail", new String[]{"Sharp beats", "Balanced", "Sharp notes"},
                settings.size == 1024 ? 0 : settings.size == 8192 ? 2 : 1, i -> settings.setSize(sizes[i]));
        slider(p -> "Quiet sounds: " + (p < 20 ? "hidden" : p < 45 ? "normal" : "boosted"), 60,
                -settings.floor - 50, p -> settings.floor = -50 - p);
        slider(p -> "Fine-tune sync (+ shows the picture later): " + (p - 10) * 50 + " ms", 20,
                settings.delay / 50 + 10, p -> settings.delay = (p - 10) * 50);
        title("Gestures: pinch sideways for time, up and down for pitch. Drag to move. Double tap resets pitch.");
        LinearLayout reset = row();
        addChip(reset, chip("Reset all settings", false, v -> {
            settings.reset();
            fillBottom();
        }));
        bottom.addView(reset);
    }

    private void choice(String label, String[] names, int selected, IntConsumer onPick) {
        title(label);
        LinearLayout row = row();
        for (int i = 0; i < names.length; i++) {
            int which = i;
            addChip(row, chip(names[i], i == selected, v -> {
                onPick.accept(which);
                settings.save();
                fillBottom();
            }));
        }
        bottom.addView(row);
    }

    private void slider(IntFunction<String> label, int max, int value, IntConsumer onChange) {
        TextView title = title(label.apply(value));
        SeekBar bar = new SeekBar(activity);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setProgressTintList(ColorStateList.valueOf(Color.WHITE));
        bar.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF666666));
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                onChange.accept(progress);
                title.setText(label.apply(progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                settings.save();
            }
        });
        bottom.addView(bar);
    }

    private void key(int code) {
        AudioManager audio = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private TextView title(String value) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextColor(0xFFAAAAAA);
        view.setPadding(dp(4), dp(14), dp(4), dp(4));
        bottom.addView(view);
        return view;
    }

    private TextView chip(String label, boolean selected, View.OnClickListener listener) {
        TextView chip = new TextView(activity);
        chip.setText(label);
        chip.setTextSize(14);
        chip.setGravity(Gravity.CENTER);
        chip.setTextColor(selected ? Color.BLACK : Color.WHITE);
        chip.setBackground(rounded(selected ? Color.WHITE : 0xFF212121, 20));
        chip.setOnClickListener(listener);
        return chip;
    }

    private void addChip(LinearLayout row, View chip) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(40), 1);
        params.setMargins(dp(4), dp(4), dp(4), dp(4));
        row.addView(chip, params);
    }

    private ImageView icon(int type, String description, View.OnClickListener listener) {
        ImageView view = new ImageView(activity);
        view.setImageDrawable(new Icon(type, Color.WHITE));
        view.setPadding(dp(12), dp(12), dp(12), dp(12));
        view.setContentDescription(description);
        view.setOnClickListener(listener);
        return view;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }
}
