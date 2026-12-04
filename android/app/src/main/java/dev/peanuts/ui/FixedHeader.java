package dev.peanuts.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import dev.nxnative.android.BananaBackgroundView;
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
 * The strip is a {@link Strip}: the bar's own colour, then the theme's drifting field over that colour (a {@link BananaBackgroundView} mirroring the window's
 * own — "把花生飘动背景往上提一点 index 在顶部固定区的背景上但是又在元素之下"), then the title and the tabs above both. The field is an <em>index</em> above the
 * strip's colour, so the covers that pass under the strip stay hidden, and the peanuts keep drifting across the header as they do across the rest of the
 * window, in step with it; the words and the buttons are drawn over them, unbroken.
 * <p>
 * The strip keeps the page's own gutter and its 8 dp under the status bar by copying the ScrollView's padding (dev.nxnative.android.Ui.page sets it from the
 * window insets), so it stands exactly where it stood inside the column — and follows a rotation or a fold without a second copy of that arithmetic here.
 */
public final class FixedHeader {
    private FixedHeader() {}

    private static final String TAG = "peanuts.fixedheader";
    private static final String GAP = "peanuts.fixedheader.gap";
    private static final String TABS = "peanuts.fixedheader.tabs";
    private static final String COLUMN = "peanuts.fixedheader.column";
    private static final String TABSBOX = "peanuts.fixedheader.tabsbox";
    private static final String LAYER = "peanuts.fixedheader.layer";

    /**
     * Puts {@code bar} at the top of {@code frame}, over the page's scrolling column, and leaves its height free at the top of that column. A frame that
     * already had one (a page built again) drops it first.
     */
    public static void attach(FrameLayout frame, View bar) {
        if (frame == null || bar == null) return;
        detach(frame);
        Context c = frame.getContext();
        Strip box = new Strip(c);
        box.setTag(TAG);
        box.setClipChildren(false);    // the tabs' line comes in 4 dp off its start, as the page's own row did
        box.setClipToPadding(false);
        box.setBackgroundColor(PUi.col(c, R.color.bn_bg));   // opaque: the covers pass under it, and they would show through the title
        // The theme's field, over the strip's colour and under the words: the window's own bananas, mirrored, so the grid is the one the rest of the page
        // shows — the same bananas, in the same places, drifting on the same clock. Drawn full-window inside a strip-sized view: this view's own bounds clip
        // it to the header, which is all that shows.
        BananaBackgroundView field = new BananaBackgroundView(c);
        field.setTag(LAYER);
        BananaBackgroundView window = windowBananas(frame);
        if (window != null) field.setField(window);
        field.setRunning(true);
        box.addView(field, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout col = new LinearLayout(c);
        col.setTag(COLUMN);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        col.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // The tabs get a box of their own, always the second row of the column: the line inside can be replaced or taken away without the column's rows
        // changing shape under a measure that is already in flight (taking rows out of a column mid-layout made a stale count of them and dropped the
        // chips). It keeps the 12 dp the owner wants between the header's buttons and the chips; gone when it holds no line, so the gap goes with it.
        LinearLayout tabs = new LinearLayout(c);
        tabs.setTag(TABSBOX);
        tabs.setOrientation(LinearLayout.VERTICAL);
        tabs.setClipChildren(false);
        tabs.setClipToPadding(false);
        tabs.setPadding(0, PUi.dp(c, 12), 0, 0);
        tabs.setVisibility(View.GONE);
        col.addView(tabs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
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
        LinearLayout col = column(frame);
        android.util.Log.i("peanuts", "setTabs line=" + (line == null ? "null" : line.getClass().getSimpleName()) + " at=" + new Exception().getStackTrace()[1]
                + " kids=" + (line == null ? -1 : ((ViewGroup) line).getChildCount()));
        if (col == null) return;
        LinearLayout tabs = tabsBox(col);   // a place of its own under the header: the line comes and goes inside it, the column's height never changes shape
        if (line == null) { tabs.removeAllViews(); tabs.setVisibility(View.GONE); place(frame, strip(frame)); return; }
        line.setTag(TABS);
        if (line.getParent() instanceof ViewGroup) ((ViewGroup) line.getParent()).removeView(line);
        tabs.removeAllViews();
        tabs.setVisibility(View.VISIBLE);
        // the page's own row was added with a -4 dp start margin so the first chip's words line up with the covers; a strip has no margins to carry it,
        // so the same 4 dp comes off this row's start padding
        tabs.setPadding(-PUi.dp(frame.getContext(), 4), 0, 0, 0);
        tabs.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        place(frame, strip(frame));
    }

    /** The drifting field goes on and off with the window's (MainActivity's resume and pause): a hidden page draws nothing */
    public static void running(FrameLayout frame, boolean on) {
        View v = layer(frame);
        if (v instanceof BananaBackgroundView) ((BananaBackgroundView) v).setRunning(on);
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
        // The page's own gutter and the 8 dp it leaves under the status bar: the words sit where they did as the column's first row. The gutter is the
        // column's padding, not the strip's: the field above has to reach the window's edge, or its grid would be shifted against the rest of the page.
        LinearLayout col = column(frame);
        if (col == null) return;
        col.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(), scroll.getPaddingRight(), 0);
        // The gap is the strip's own height, not the box's: the box adds the ScrollView's top padding (the status bar plus 8 dp) as padding above the bar,
        // and the ScrollView already leaves exactly that much above its first child. Taking the box meant that padding was counted twice — a dead band
        // of a status bar's height between the header and the first row of games (the owner's "上面标题和下面内容区域你搞那么大间隙干什么").
        int h = 0;
        for (int i = 0; i < col.getChildCount(); i++) {
            View r = col.getChildAt(i);
            if (r.getVisibility() == View.GONE) continue;
            h += r.getHeight();
        }
        View pageCol = column(scroll);
        if (!(pageCol instanceof ViewGroup) || h <= 0) return;
        ViewGroup c = (ViewGroup) pageCol;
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

    /**
     * How many pixels the pinned strip takes from the top of the page's band (the header, and the tabs' line under it). Asked before the window's first
     * layout too — the library sizes the split's pane from it while the strip has not been measured yet — so an unmeasured strip is measured here, which is
     * the height the layout will give it.
     */
    public static int height(FrameLayout frame) {
        View box = strip(frame);
        if (box == null) return 0;
        int h = box.getHeight();
        if (h > 0) return h;
        int w = frame.getWidth();
        if (w <= 0) w = frame.getResources().getDisplayMetrics().widthPixels;
        box.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return box.getMeasuredHeight();
    }

    private static View strip(FrameLayout frame) {
        if (frame == null) return null;
        for (int i = 0; i < frame.getChildCount(); i++) {
            View v = frame.getChildAt(i);
            if (TAG.equals(v.getTag())) return v;
        }
        return null;
    }

    private static LinearLayout column(FrameLayout frame) {
        View box = strip(frame);
        if (!(box instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) box;
        for (int i = 0; i < g.getChildCount(); i++) if (COLUMN.equals(g.getChildAt(i).getTag()) && g.getChildAt(i) instanceof LinearLayout) return (LinearLayout) g.getChildAt(i);
        return null;
    }

    /** The column's second row: the box the tabs' line lives in (see attach) */
    private static LinearLayout tabsBox(LinearLayout col) {
        for (int i = 0; i < col.getChildCount(); i++) if (TABSBOX.equals(col.getChildAt(i).getTag()) && col.getChildAt(i) instanceof LinearLayout) return (LinearLayout) col.getChildAt(i);
        LinearLayout l = new LinearLayout(col.getContext());
        l.setTag(TABSBOX);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setVisibility(View.GONE);
        col.addView(l, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return l;
    }

    private static View layer(FrameLayout frame) {
        View box = strip(frame);
        if (!(box instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) box;
        for (int i = 0; i < g.getChildCount(); i++) if (LAYER.equals(g.getChildAt(i).getTag())) return g.getChildAt(i);
        return null;
    }

    /** The window's own drifting field (MainActivity adds it as the frame's first child): the strip's layer mirrors its grid */
    private static BananaBackgroundView windowBananas(FrameLayout frame) {
        for (int i = 0; i < frame.getChildCount(); i++) if (frame.getChildAt(i) instanceof BananaBackgroundView) return (BananaBackgroundView) frame.getChildAt(i);
        return null;
    }

    private static ScrollView page(FrameLayout frame) {
        for (int i = 0; i < frame.getChildCount(); i++) if (frame.getChildAt(i) instanceof ScrollView) return (ScrollView) frame.getChildAt(i);
        return null;
    }

    private static View column(ScrollView scroll) {
        return scroll == null || scroll.getChildCount() == 0 ? null : scroll.getChildAt(0);
    }

    /**
     * The strip: its height is the column's (the title and the tabs), and the field behind it takes exactly that height. A plain FrameLayout would measure
     * the field against the window's height (a MATCH_PARENT child of a wrap_content parent gets the parent's whole spec), and the field's grid would be
     * sized for the window while the strip only showed its first hundred pixels — the same bananas, but at the wrong scale. Measuring the column first fixes
     * both: the strip is as tall as its words, and the field is as tall as the strip.
     */
    private static final class Strip extends FrameLayout {
        Strip(Context c) { super(c); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int w = MeasureSpec.makeMeasureSpec(Math.max(0, width - getPaddingLeft() - getPaddingRight()), MeasureSpec.EXACTLY);
            int height = 0;
            // the column measures itself (its rows, their margins and its own padding); the field behind it is then given exactly that height
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == View.GONE || c.getLayoutParams().height == LayoutParams.MATCH_PARENT) continue;
                c.measure(w, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                height = Math.max(height, c.getMeasuredHeight());
            }
            height += getPaddingTop() + getPaddingBottom();
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == View.GONE || c.getLayoutParams().height != LayoutParams.MATCH_PARENT) continue;
                c.measure(w, MeasureSpec.makeMeasureSpec(Math.max(0, height - getPaddingTop() - getPaddingBottom()), MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(width, height);
        }
    }
}
