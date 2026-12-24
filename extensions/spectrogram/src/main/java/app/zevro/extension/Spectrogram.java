package app.zevro.extension;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

/**
 * Puts a button into the player's top bar, left of the three dot menu (YouTube Music 9.35.54,
 * layout watch_while_layout). Being part of the bar, it shows and hides with the player.
 */
@SuppressWarnings("unused")
public final class Spectrogram {
    private static final String TAG = "zevro_spectrogram";

    public static void attach(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        // The player is inflated after onCreate, so look again before each frame until it is there.
        decor.getViewTreeObserver().addOnPreDrawListener(() -> {
            try {
                add(activity);
            } catch (Exception e) {
                android.util.Log.e("ZevroSpectrogram", "Could not add the button", e);
            }
            return true;
        });
    }

    private static void add(Activity activity) {
        View controls = find(activity, null, "player_top_controls");
        if (controls == null || controls.findViewWithTag(TAG) != null) return;
        View menu = find(activity, controls, "contextual_menu");
        if (menu == null || !(menu.getParent() instanceof LinearLayout)) return;
        LinearLayout bar = (LinearLayout) menu.getParent();
        int size = (int) (48 * activity.getResources().getDisplayMetrics().density);

        TextView button = new TextView(activity);
        button.setTag(TAG);
        button.setText("\u224B");
        button.setTextSize(26);
        button.setTextColor(Color.WHITE);
        button.setGravity(Gravity.CENTER);
        button.setContentDescription("Spectrogram");
        button.setOnClickListener(v -> Screen.open(activity));
        bar.addView(button, bar.indexOfChild(menu), new LinearLayout.LayoutParams(size, size));

        // Widen the empty space on the left as much, so the song/video switch stays centered.
        for (int i = 0; i < bar.getChildCount(); i++) {
            View child = bar.getChildAt(i);
            if (child instanceof Space) {
                ViewGroup.LayoutParams params = child.getLayoutParams();
                params.width += size;
                child.setLayoutParams(params);
                break;
            }
        }
    }

    private static View find(Activity activity, View root, String name) {
        int id = activity.getResources().getIdentifier(name, "id", activity.getPackageName());
        if (id == 0) return null;
        return root == null ? activity.findViewById(id) : root.findViewById(id);
    }
}
