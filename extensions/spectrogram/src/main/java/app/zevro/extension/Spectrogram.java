package app.zevro.extension;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * A floating button that opens the spectrogram page. It can be dragged.
 * A long press copies the names of the views on screen, to find a fixed place for it later.
 */
@SuppressWarnings("unused")
public final class Spectrogram {
    public static void attach(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        decor.post(() -> {
            try {
                add(activity);
            } catch (Exception e) {
                android.util.Log.e("ZevroSpectrogram", "Could not attach", e);
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private static void add(Activity activity) {
        DisplayMetrics screen = activity.getResources().getDisplayMetrics();
        float dp = screen.density;
        int size = (int) (44 * dp);
        SharedPreferences prefs = activity.getSharedPreferences("zevro_spectrogram_button", Context.MODE_PRIVATE);

        TextView button = new TextView(activity);
        button.setText("\u224B");
        button.setTextSize(26);
        button.setTextColor(Color.WHITE);
        button.setGravity(Gravity.CENTER);
        button.setContentDescription("Spectrogram");
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xCC333333);
        button.setBackground(circle);
        // Above the player, which is raised over the rest of the app.
        button.setElevation(100 * dp);

        activity.addContentView(button, new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.LEFT));
        // Starts left of the player's three dot menu.
        button.setX(Math.min(prefs.getFloat("x", screen.widthPixels - 100 * dp), screen.widthPixels - size));
        button.setY(Math.min(prefs.getFloat("y", 36 * dp), screen.heightPixels - size));

        GestureDetector gesture = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
            private float offsetX, offsetY;

            @Override
            public boolean onDown(MotionEvent e) {
                offsetX = button.getX() - e.getRawX();
                offsetY = button.getY() - e.getRawY();
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                Screen.open(activity);
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                button.setX(b.getRawX() + offsetX);
                button.setY(b.getRawY() + offsetY);
                prefs.edit().putFloat("x", button.getX()).putFloat("y", button.getY()).apply();
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                copyLayout(activity);
            }
        });
        button.setOnTouchListener((v, event) -> gesture.onTouchEvent(event));
    }

    private static void copyLayout(Activity activity) {
        StringBuilder out = new StringBuilder();
        describe(activity.getWindow().getDecorView(), 0, out);
        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("layout", out.toString()));
        Toast.makeText(activity, "Screen layout copied", Toast.LENGTH_SHORT).show();
    }

    /** Visible views in the upper quarter of the screen: class, id and position. */
    private static void describe(View view, int depth, StringBuilder out) {
        if (view.getVisibility() != View.VISIBLE || out.length() > 12000) return;
        Rect r = new Rect();
        int limit = view.getResources().getDisplayMetrics().heightPixels / 4;
        if (view.getGlobalVisibleRect(r) && r.top < limit && r.bottom < limit * 2) {
            String id = "";
            try {
                if (view.getId() != View.NO_ID) id = view.getResources().getResourceEntryName(view.getId());
            } catch (Exception ignored) {
                // Generated ids have no name.
            }
            out.append(depth).append(' ').append(view.getClass().getSimpleName()).append(' ').append(id)
                    .append(' ').append(r.toShortString()).append('\n');
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) describe(group.getChildAt(i), depth + 1, out);
        }
    }
}
