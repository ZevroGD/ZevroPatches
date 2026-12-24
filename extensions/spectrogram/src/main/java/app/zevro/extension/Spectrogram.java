package app.zevro.extension;

import android.app.Activity;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;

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

    /**
     * The bar is full, so the button takes a slot instead of adding one: the cast button's place when
     * there is no cast button, otherwise the empty space next to the collapse arrow.
     */
    private static void add(Activity activity) {
        View controls = find(activity, null, "player_top_controls");
        if (controls == null) return;
        View cast = find(activity, controls, "cast_button_container");
        if (!(cast instanceof ViewGroup) || !(cast.getParent() instanceof LinearLayout)) return;
        LinearLayout bar = (LinearLayout) cast.getParent();
        int size = (int) (48 * activity.getResources().getDisplayMetrics().density);

        FrameLayout left = bar.findViewWithTag(TAG + "_left");
        View button = bar.findViewWithTag(TAG);
        if (button == null) {
            for (int i = 0; i < bar.getChildCount(); i++) {
                if (bar.getChildAt(i) instanceof Space) {
                    left = new FrameLayout(activity);
                    left.setTag(TAG + "_left");
                    bar.removeViewAt(i);
                    bar.addView(left, i, new LinearLayout.LayoutParams(size, size));
                    break;
                }
            }
            if (left == null) return;
            ImageView icon = new ImageView(activity);
            icon.setTag(TAG);
            icon.setImageDrawable(new Icon(Icon.WAVES, Color.WHITE));
            icon.setPadding(size / 4, size / 4, size / 4, size / 4);
            icon.setContentDescription("Spectrogram");
            icon.setOnClickListener(v -> Screen.open(activity));
            bar.addView(icon, bar.indexOfChild(cast), new LinearLayout.LayoutParams(size, size));
            button = icon;
        }
        if (left == null) return;

        ViewGroup castGroup = (ViewGroup) cast;
        boolean casting = false;
        for (int i = 0; i < castGroup.getChildCount(); i++) {
            casting |= castGroup.getChildAt(i).getVisibility() == View.VISIBLE;
        }
        int castVisibility = casting ? View.VISIBLE : View.GONE;
        if (cast.getVisibility() != castVisibility) cast.setVisibility(castVisibility);

        if (casting && button.getParent() != left) {
            bar.removeView(button);
            left.addView(button, new FrameLayout.LayoutParams(size, size));
        } else if (!casting && button.getParent() != bar) {
            left.removeView(button);
            bar.addView(button, bar.indexOfChild(cast), new LinearLayout.LayoutParams(size, size));
        }
    }

    private static View find(Activity activity, View root, String name) {
        int id = activity.getResources().getIdentifier(name, "id", activity.getPackageName());
        if (id == 0) return null;
        return root == null ? activity.findViewById(id) : root.findViewById(id);
    }
}
