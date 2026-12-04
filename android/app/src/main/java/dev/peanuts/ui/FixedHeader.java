package dev.peanuts.ui;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import dev.nxnative.android.R;

/**
 * PEANUTS: Home's header stands still at the top of the window while the games scroll under it. Upstream builds its header as the first row of the page's
 * column, so it went up with everything else as soon as the player scrolled — the title, Find, Sort, View, Build all, FAQ and Settings all slid away, and the
 * library was left with no way to act on it. The header is a sibling of the page now, in the window's frame, and the page's column keeps a gap of its height
 * at the top; the games go by beneath.
 * <p>
 * The header keeps the page's own gutter and its 8 dp under the status bar by copying the ScrollView's padding (dev.nxnative.android.Ui.page sets it from the
 * window insets), so it stands exactly where it stood inside the column — and follows a rotation or a fold without a second copy of that arithmetic here.
 */
public final class FixedHeader {
    private FixedHeader() {}

    private static final String TAG = "peanuts.fixedheader";
    private static final String GAP = "peanuts.fixedheader.gap";

    /**
     * Puts {@code bar} at the top of {@code frame}, over the page's scrolling column, and leaves its height free at the top of that column. A frame that
     * already had one (a page built again) drops it first.
     */
    public static void attach(FrameLayout frame, View bar) {
        if (frame == null || bar == null) return;
        detach(frame);
        FrameLayout box = new FrameLayout(frame.getContext());
        box.setTag(TAG);
        box.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.setBackgroundColor(PUi.col(frame.getContext(), R.color.bn_bg));   // opaque: the covers pass under it, and they would show through the title
        frame.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        // The page's padding is set when its insets arrive, which may be after this: both a first sync and every insets pass go through place()
        box.setOnApplyWindowInsetsListener((v, in) -> { place(frame, box); return in; });
        box.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> place(frame, box));
        place(frame, box);
        box.requestApplyInsets();
    }

    /** Takes the header (and the page's gap) off {@code frame}: a page that is not Home has none */
    public static void detach(FrameLayout frame) {
        if (frame == null) return;
        for (int i = frame.getChildCount() - 1; i >= 0; i--) if (TAG.equals(frame.getChildAt(i).getTag())) frame.removeViewAt(i);
        ScrollView scroll = page(frame);
        View col = column(scroll);
        if (col instanceof ViewGroup) for (int i = ((ViewGroup) col).getChildCount() - 1; i >= 0; i--) {
            View c = ((ViewGroup) col).getChildAt(i);
            if (GAP.equals(c.getTag())) ((ViewGroup) col).removeViewAt(i);
        }
    }

    /** The bar's place, and the gap its height leaves at the top of the page's column */
    private static void place(FrameLayout frame, View box) {
        ScrollView scroll = page(frame);
        if (scroll == null) return;
        // The page's own gutter and the 8 dp it leaves under the status bar: the bar sits where it did as the column's first row
        box.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(), scroll.getPaddingRight(), 0);
        // The gap is the bar's OWN height, not the box's: the box adds the ScrollView's top padding (the status bar plus 8 dp) as padding above the bar,
        // and the ScrollView already leaves exactly that much above its first child. Taking the box meant that padding was counted twice — a dead band
        // of a status bar's height between the header and the first row of games (the owner's "上面标题和下面内容区域你搞那么大间隙干什么").
        View bar = box instanceof ViewGroup && ((ViewGroup) box).getChildCount() > 0 ? ((ViewGroup) box).getChildAt(0) : null;
        int h = bar == null ? 0 : bar.getHeight();
        View col = column(scroll);
        if (!(col instanceof ViewGroup) || h <= 0) return;
        ViewGroup c = (ViewGroup) col;
        View gap = null;
        for (int i = 0; i < c.getChildCount(); i++) if (GAP.equals(c.getChildAt(i).getTag())) { gap = c.getChildAt(i); break; }
        if (gap == null) {
            gap = new View(frame.getContext());
            gap.setTag(GAP);
            c.addView(gap, 0, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        } else if (gap.getLayoutParams().height != h) {
            gap.getLayoutParams().height = h;
            gap.requestLayout();
        }
    }

    private static ScrollView page(FrameLayout frame) {
        for (int i = 0; i < frame.getChildCount(); i++) if (frame.getChildAt(i) instanceof ScrollView) return (ScrollView) frame.getChildAt(i);
        return null;
    }

    private static View column(ScrollView scroll) {
        return scroll == null || scroll.getChildCount() == 0 ? null : scroll.getChildAt(0);
    }
}
