package app.zevro.extension;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;

/** Adds the toggle button and the spectrogram to the main activity. */
@SuppressWarnings("unused")
public final class Spectrogram {
    public static void attach(Activity activity) {
        activity.getWindow().getDecorView().post(() -> {
            try {
                float dp = activity.getResources().getDisplayMetrics().density;
                SpectrogramView view = new SpectrogramView(activity);
                view.setVisibility(View.GONE);
                Analyzer.enabled = false;
                activity.addContentView(view, new FrameLayout.LayoutParams(-1, (int) (220 * dp)));
                view.applyLayout();

                Button button = new Button(activity);
                button.setText("\u224B");
                button.setAlpha(0.6f);
                button.setOnClickListener(v -> {
                    boolean show = view.getVisibility() != View.VISIBLE;
                    Analyzer.enabled = show;
                    view.setVisibility(show ? View.VISIBLE : View.GONE);
                });
                FrameLayout.LayoutParams params =
                        new FrameLayout.LayoutParams((int) (44 * dp), (int) (44 * dp), 8388629); // end, center
                activity.addContentView(button, params);
            } catch (Exception e) {
                android.util.Log.e("ZevroSpectrogram", "Could not attach", e);
            }
        });
    }
}
