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
 * library was left with no way to act on it. The header is a sibling of the page now, in the window's frame, and the page's column keeps a gap of the pinned
 * strip's height at the top; the games go by beneath.
 * <p>
 * The tabs' line ("全部 / 已就绪 / 暂不支持" and Continue) is pinned with it: it was the page's next row, so the filter chips ran off the moment the owner
 * scrolled the left column — "你怎么把这个胶囊带跑了". {@link #setTabs} puts that row in the same fixed strip, under the header, and the gap grows by its
 * height; the covers start under both and scroll under both.
 * <p>
 * The strip keeps the page's own gutter and its 8 dp under the status bar by copying the ScrollView's padding (dev.nxnative.android.Ui.page sets it from the
 * window insets), so it stands exactly where it stood inside the column — and follows a rotation or a fold without a second copy of that arithmetic here.
 */
public final class FixedHeader {
    private FixedHeader() {}

    private static final String TAG = "peanuts.fixedheader";
    private static final String GAP = "peanuts.fixedheader.gap";
    private static final String TABS = "peanuts.fixedheader.tabs";

    /**
     * Puts {@code bar} at the top of {@code frame}, over the page's scrolling column, and leaves its height free at the top of that column. A frame that
     * already had one (a page built again) drops it first.
     */
    public static void attach(FrameLayout frame, View bar) {
        if (frame == null || bar == null) return;
        detach(frame);
        LinearLayout box = new LinearLayout(frame.getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setTag(TAG);
        box.setClipChildren(false);    // the tabs' line comes in 4 dp off its start, as the page's own row did
        box.setClipToPadding(false);
        box.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.setBackgroundColor(PUi.col(frame.getContext(), R.color.bn_bg));   // opaque: the covers pass under it, and they would show through the title
        frame.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        // The page's padding is set when its insets arrive, which may be after this: both a first sync and every insets pass go through place()
        box.setOnApplyWindowInsetsListener((v, in) -> { place(frame, box); return in; });
        box.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> place(frame, box));
        place(frame, box);
        box.requestApplyInsets();
    }

    /**
     * The tabs' line (and Continue), pinned under the header. {@code line} is expected to be laid out with the page's left inset already in its padding —
     * it was the page's own row — so it goes in as it is. A null {@code line} takes the previous one away (a view with no tabs).
     */
    public static void setTabs(FrameLayout frame, View line) {
        LinearLayout box = strip(frame);
        if (box == null) return;
        for (int i = box.getChildCount() - 1; i >= 1; i--) box.removeViewAt(i);   // child 0 is the header itself
        if (line == null) { place(frame, box); return; }
        line.setTag(TABS);
        if (line.getParent() instanceof ViewGroup) ((ViewGroup) line.getParent()).removeView(line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        // the page's own row was added with a -4 dp start margin so the first chip's words line up with the covers; a strip has no margins to carry it,
        // so the same 4 dp comes off this row's start padding
        lp.leftMargin = -PUi.dp(frame.getContext(), 4);
        box.addView(line, lp);
        place(frame, box);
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

    /** The bar's place, and the gap its height (plus the tabs') leaves at the top of the page's column */
    private static void place(FrameLayout frame, View box) {
        ScrollView scroll = page(frame);
        if (scroll == null) return;
        // The page's own gutter and the 8 dp it leaves under the status bar: the bar sits where it did as the column's first row
        box.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(), scroll.getPaddingRight(), 0);
        // The gap is the strip's own height, not the box's: the box adds the ScrollView's top padding (the status bar plus 8 dp) as padding above the bar,
        // and the ScrollView already leaves exactly that much above its first child. Taking the box meant that padding was counted twice — a dead band
        // of a status bar's height between the header and the first row of games (the owner's "上面标题和下面内容区域你搞那么大间隙干什么").
        int h = 0;
        if (box instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) box).getChildCount(); i++) h += ((ViewGroup) box).getChildAt(i).getHeight();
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

    /** Whether {@code frame} has a fixed header (Home does; every other page keeps its header in the column) */
    public static boolean has(FrameLayout frame) {
        return strip(frame) != null;
    }

    /** How many pixels the pinned strip takes from the top of the page's band (the header, and the tabs' line under it) */
    public static int height(FrameLayout frame) {
        LinearLayout box = strip(frame);
        return box == null ? 0 : box.getHeight();
    }

    private static LinearLayout strip(FrameLayout frame) {
        if (frame == null) return null;
        for (int i = 0; i < frame.getChildCount(); i++) {
            View v = frame.getChildAt(i);
            if (TAG.equals(v.getTag()) && v instanceof LinearLayout) return (LinearLayout) v;
        }
        return null;
    }

    private static ScrollView page(FrameLayout frame) {
        for (int i = 0; i < frame.getChildCount(); i++) if (frame.getChildAt(i) instanceof ScrollView) return (ScrollView) frame.getChildAt(i);
        return null;
    }

    private static View column(ScrollView scroll) {
        return scroll == null || scroll.getChildCount() == 0 ? null : scroll.getChildAt(0);
    }
}
