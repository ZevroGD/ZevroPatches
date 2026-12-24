package app.zevro.extension;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Keeps a button next to the player's three dot menu, which opens the spectrogram page. */
@SuppressWarnings("unused")
public final class Spectrogram {
    public static void attach(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        decor.post(() -> {
            try {
                float dp = activity.getResources().getDisplayMetrics().density;
                int size = (int) (48 * dp);
                TextView button = new TextView(activity);
                button.setText("\u224B");
                button.setTextSize(28);
                button.setTextColor(Color.WHITE);
                button.setGravity(Gravity.CENTER);
                button.setContentDescription("Spectrogram");
                button.setOnClickListener(v -> Screen.open(activity));
                activity.addContentView(button, new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.LEFT));

                int id = activity.getResources()
                        .getIdentifier("player_overflow_button", "id", activity.getPackageName());
                if (id == 0) { // unknown app version: keep it reachable in the top right
                    button.setX(activity.getResources().getDisplayMetrics().widthPixels - 2 * size);
                    button.setY(size);
                    return;
                }
                button.setVisibility(View.INVISIBLE);
                Rect visible = new Rect();
                int[] at = new int[2], parentAt = new int[2];
                decor.getViewTreeObserver().addOnPreDrawListener(() -> {
                    View menu = activity.findViewById(id);
                    boolean show = menu != null && menu.isShown() && opaque(menu)
                            && menu.getGlobalVisibleRect(visible) && visible.width() == menu.getWidth();
                    if (show) {
                        menu.getLocationInWindow(at);
                        ((View) button.getParent()).getLocationInWindow(parentAt);
                        button.setX(at[0] - parentAt[0] - size);
                        button.setY(at[1] - parentAt[1] + (menu.getHeight() - size) / 2f);
                    }
                    button.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
                    return true;
                });
            } catch (Exception e) {
                android.util.Log.e("ZevroSpectrogram", "Could not attach", e);
            }
        });
    }

    private static boolean opaque(View view) {
        float alpha = view.getAlpha();
        for (ViewParent p = view.getParent(); p instanceof View; p = p.getParent()) alpha *= ((View) p).getAlpha();
        return alpha > 0.5f;
    }
}
