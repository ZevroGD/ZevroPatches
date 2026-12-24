package app.zevro.extension;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** The few icons the patch needs, drawn on a 24 by 24 grid. */
final class Icon extends Drawable {
    static final int WAVES = 0, DOWN = 1, SLIDERS = 2, PREVIOUS = 3, PLAY = 4, PAUSE = 5, NEXT = 6;

    int type;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);

    Icon(int type, int color) {
        this.type = type;
        fill.setColor(color);
        line.setColor(color);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        canvas.save();
        canvas.translate(b.left, b.top);
        canvas.scale(b.width() / 24f, b.height() / 24f);
        Path path = new Path();
        if (type == WAVES) { // level bars
            float[] heights = {3, 7, 10, 5, 8, 3};
            for (int i = 0; i < heights.length; i++) {
                float x = 2 + i * 4;
                canvas.drawLine(x, 12 - heights[i], x, 12 + heights[i], line);
            }
        } else if (type == DOWN) {
            path.moveTo(5, 9);
            path.lineTo(12, 16);
            path.lineTo(19, 9);
            canvas.drawPath(path, line);
        } else if (type == SLIDERS) {
            float[] knobs = {8, 16, 10};
            for (int i = 0; i < 3; i++) {
                float y = 5 + i * 7;
                canvas.drawLine(3, y, 21, y, line);
                canvas.drawCircle(knobs[i], y, 2.5f, fill);
            }
        } else if (type == PAUSE) {
            canvas.drawRect(6, 5, 10, 19, fill);
            canvas.drawRect(14, 5, 18, 19, fill);
        } else {
            boolean back = type == PREVIOUS;
            if (back) canvas.scale(-1, 1, 12, 12);
            float left = type == PLAY ? 8 : 5;
            path.moveTo(left, 5);
            path.lineTo(left + 11, 12);
            path.lineTo(left, 19);
            path.close();
            canvas.drawPath(path, fill);
            if (type != PLAY) canvas.drawRect(17, 5, 19, 19, fill);
        }
        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        line.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        fill.setColorFilter(filter);
        line.setColorFilter(filter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
