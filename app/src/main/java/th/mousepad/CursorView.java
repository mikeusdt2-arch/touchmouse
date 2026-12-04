package th.mousepad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Arrow cursor. The tip (hotspot) sits HOT pixels from the view's top-left corner. */
final class CursorView extends View {
    static final float HOT = 2f;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private boolean flashing;
    private boolean holding;
    private final Runnable clearFlash = new Runnable() {
        @Override public void run() {
            flashing = false;
            invalidate();
        }
    };

    CursorView(Context c) {
        super(c);
        fill.setStyle(Paint.Style.FILL);
        edge.setStyle(Paint.Style.STROKE);
        edge.setColor(0xFFFFFFFF);
        edge.setStrokeWidth(2f);
        edge.setStrokeJoin(Paint.Join.ROUND);
    }

    void flash() {
        flashing = true;
        invalidate();
        removeCallbacks(clearFlash);
        postDelayed(clearFlash, 150);
    }

    void setHolding(boolean h) {
        holding = h;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth() - 2 * HOT;
        float h = getHeight() - 2 * HOT;
        path.reset();
        path.moveTo(HOT, HOT);
        path.lineTo(HOT, HOT + 0.86f * h);
        path.lineTo(HOT + 0.21f * w, HOT + 0.68f * h);
        path.lineTo(HOT + 0.37f * w, HOT + h);
        path.lineTo(HOT + 0.50f * w, HOT + 0.93f * h);
        path.lineTo(HOT + 0.35f * w, HOT + 0.62f * h);
        path.lineTo(HOT + 0.62f * w, HOT + 0.62f * h);
        path.close();
        fill.setColor(flashing ? 0xFFFF3B30 : (holding ? 0xFFFF9500 : 0xFF111111));
        canvas.drawPath(path, fill);
        canvas.drawPath(path, edge);
    }
}
