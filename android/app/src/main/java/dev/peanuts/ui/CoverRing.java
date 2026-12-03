package dev.peanuts.ui;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * The focus ring of a cover. A rounded GradientDrawable in a StateListDrawable was laid out on the view's content box with a 20 dp corner: on a box 4 dp
 * smaller than the art, that corner's arc crossed the art's own 16 dp one and a sliver of the picture showed outside the ring at every corner. Here the
 * ring is the art's rounded rect grown by the stroke alone, so the two corners share their centre and the stroke stays outside the picture all the way round.
 *
 * It is laid out on the cell's whole bounds (see {@link FullBounds}) and insets them by the cell's padding itself: the straight runs then sit in that 4 dp
 * margin, where the view's canvas is not clipped, so the ring shows all the way round and not only at its corners.
 *
 * It shows for the focus, and for the activated state (split: the game the pane shows).
 */
final class CoverRing extends Drawable {
    private final int artRadius;   // the art's corner radius, in px
    private final int inset;       // the cell's padding: from the cell's edge to the art's edge, in px
    private final int stroke;      // the ring's width, in px
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean on;

    CoverRing(int artRadius, int inset, int stroke, int color) {
        this.artRadius = artRadius;
        this.inset = inset;
        this.stroke = stroke;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(color);
    }

    @Override public void draw(Canvas canvas) {
        if (!on) return;
        Rect b = getBounds();
        if (b.width() <= 0 || b.height() <= 0) return;
        float out = stroke / 2f;   // the stroke sits just outside the picture, its width in the free margin the cell keeps
        rect.set(b.left + inset - out, b.top + inset - out, b.right - inset + out, b.bottom - inset + out);
        canvas.drawRoundRect(rect, artRadius + out, artRadius + out, paint);
    }

    @Override public boolean isStateful() { return true; }
    @Override public boolean hasFocusStateSpecified() { return true; }
    @Override protected boolean onStateChange(int[] state) {
        boolean now = false;
        for (int s : state) if (s == android.R.attr.state_focused || s == android.R.attr.state_activated) { now = true; break; }
        if (now == on) return false;
        on = now;
        invalidateSelf();
        return true;
    }

    @Override public boolean setState(int[] state) { return super.setState(state); }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
