package dev.peanuts.ui;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Lays a view's foreground out on the view's whole bounds, padding included. A View draws its foreground inside its padding (ForegroundInfo lays it out on the
 * content box, and setForegroundInsidePadding, which would change that, is hidden), so a Grid / Covers cell's ring was drawn on the poster itself instead of in
 * the 4 dp the cell reserves for it: the ring's stroke covered the poster's edge and its 20 dp corner sat where the poster's 16 dp corner is, leaving a dark
 * sliver of art outside the ring at every corner. With the whole bounds the same geometry reads as written: a 3 dp ring 4 dp outside the cover, its 20 dp
 * corner concentric with the cover's 16 dp one. It follows the view's scroll as {@link FocusFrame} does (a cover cell does not scroll; this keeps the two alike).
 */
public final class FullBounds extends Drawable {
    private final View view;
    private final Drawable inner;
    private final Rect full = new Rect();

    private FullBounds(View view, Drawable inner) {
        this.view = view;
        this.inner = inner;
        inner.setCallback(relay);
    }

    /** The drawable laid out on this view's whole bounds (padding included) */
    public static Drawable at(View view, Drawable d) {
        return d == null ? null : new FullBounds(view, d);
    }

    @Override public void draw(Canvas canvas) {
        int w = view.getWidth(), h = view.getHeight();
        if (w <= 0 || h <= 0) { inner.draw(canvas); return; }
        full.set(0, 0, w, h);
        if (!full.equals(inner.getBounds())) inner.setBounds(full);
        int sx = view.getScrollX(), sy = view.getScrollY();
        if (sx == 0 && sy == 0) { inner.draw(canvas); return; }
        int save = canvas.save();
        canvas.translate(sx, sy);
        inner.draw(canvas);
        canvas.restoreToCount(save);
    }

    // the framework's bounds are the content box: the full bounds are set in draw
    @Override protected void onBoundsChange(Rect bounds) { }

    // Drawable.setCallback is final: the ring's own redraws (a state change) reach the view through this relay
    private final Drawable.Callback relay = new Drawable.Callback() {
        @Override public void invalidateDrawable(Drawable who) { invalidateSelf(); }
        @Override public void scheduleDrawable(Drawable who, Runnable what, long when) { scheduleSelf(what, when); }
        @Override public void unscheduleDrawable(Drawable who, Runnable what) { unscheduleSelf(what); }
    };

    // the ring is a StateListDrawable under a LayerDrawable: the state must reach it, or the focused ring never shows
    @Override public boolean isStateful() { return inner.isStateful(); }
    @Override public boolean hasFocusStateSpecified() { return inner.hasFocusStateSpecified(); }
    @Override public boolean setState(int[] stateSet) { return inner.setState(stateSet); }

    // the ripple under the ring still starts at the finger and fades in and out with the view
    @Override public void setHotspot(float x, float y) { inner.setHotspot(x, y); }
    @Override public void setHotspotBounds(int left, int top, int right, int bottom) { inner.setHotspotBounds(left, top, right, bottom); }
    @Override public boolean setVisible(boolean visible, boolean restart) { return inner.setVisible(visible, restart) || super.setVisible(visible, restart); }

    @Override public void setAlpha(int alpha) { inner.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) { inner.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public boolean getPadding(Rect padding) { return inner.getPadding(padding); }
}
