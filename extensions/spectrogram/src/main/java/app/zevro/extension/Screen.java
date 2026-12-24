package app.zevro.extension;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.media.AudioManager;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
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
        add(bar, button("\u2715  Close", v -> dialog.dismiss()), 0);
        bar.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1));
        add(bar, button("Settings", v -> {
            showingSettings = !showingSettings;
            ((Button) v).setText(showingSettings ? "Done" : "Settings");
            fillBottom();
        }), 0);
        root.addView(bar);
        root.addView(new SpectrogramView(activity, settings), new LinearLayout.LayoutParams(-1, 0, 1));

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(bottom);
        int height = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.28f);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, height));
        fillBottom();

        dialog.setContentView(root);
        dialog.setOnDismissListener(d -> {
            Analyzer.enabled = false;
            settings.save();
        });
        Analyzer.enabled = true;
        dialog.show();
        dialog.getWindow().setLayout(-1, -1);
    }

    private void fillBottom() {
        bottom.removeAllViews();
        if (showingSettings) fillSettings();
        else fillControls();
    }

    private void fillControls() {
        title("Show");
        LinearLayout presets = row();
        String[] names = {"Everything", "Bass", "Voice"};
        for (int i = 0; i < names.length; i++) {
            int which = i;
            add(presets, button(names[i], v -> settings.preset(which)), 1);
        }
        bottom.addView(presets);
        slider(p -> "Time on screen: " + (p + 2) + " s", 28, Math.round(settings.seconds) - 2,
                p -> settings.seconds = p + 2);

        LinearLayout media = row();
        add(media, button("\u23EE", v -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)), 1);
        add(media, button("\u23EF", v -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)), 1);
        add(media, button("\u23ED", v -> key(KeyEvent.KEYCODE_MEDIA_NEXT)), 1);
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
        slider(p -> "Delay picture to match the sound: " + p * 50 + " ms", 20, settings.delay / 50,
                p -> settings.delay = p * 50);
        title("Gestures: pinch sideways for time, up and down for pitch. Drag to move. Double tap resets pitch.");
        bottom.addView(button("Reset all settings", v -> {
            settings.reset();
            fillBottom();
        }));
    }

    private void choice(String label, String[] names, int selected, IntConsumer onPick) {
        title(label);
        LinearLayout row = row();
        for (int i = 0; i < names.length; i++) {
            int which = i;
            Button button = button(names[i], v -> {
                onPick.accept(which);
                settings.save();
                fillBottom();
            });
            button.setTextColor(i == selected ? Color.BLACK : Color.WHITE);
            button.getBackground().setTint(i == selected ? Color.WHITE : 0xFF333333);
            add(row, button, 1);
        }
        bottom.addView(row);
    }

    private void slider(IntFunction<String> label, int max, int value, IntConsumer onChange) {
        TextView title = title(label.apply(value));
        SeekBar bar = new SeekBar(activity);
        bar.setMax(max);
        bar.setProgress(value);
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
        view.setTextColor(0xFFBBBBBB);
        view.setPadding(32, 20, 32, 4);
        bottom.addView(view);
        return view;
    }

    private Button button(String label, View.OnClickListener listener) {
        Button button = new Button(activity);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setOnClickListener(listener);
        return button;
    }

    private static void add(LinearLayout row, View view, int weight) {
        row.addView(view, new LinearLayout.LayoutParams(weight == 0 ? -2 : 0, -2, weight));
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
