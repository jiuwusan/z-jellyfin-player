package cn.jiuwusan.jellyfin.player;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.List;

final class LibraryUi {
    static final int BACKGROUND = 0xff101010;
    static final int PANEL = 0xff202020;
    static final int SURFACE = 0xff181818;
    static final int INPUT = 0xff292929;
    static final int LINE = 0x23ffffff;
    static final int TEXT = Color.WHITE;
    static final int MUTED = 0xffd2d2d2;
    static final int ACCENT = 0xff00a4dc;
    static final int ACCENT_LIGHT = 0xff70d5f5;
    static final int[] PROGRESS_GRADIENT = { 0xff1b7ce0, 0xff06a4e6, 0xff45e0f5 };
    static final float[] PROGRESS_STOPS = { 0f, 0.55f, 1f };
    static final int ON_ACCENT = Color.WHITE;
    static final int SELECTED = 0x2500a4dc;
    static final int ERROR = 0xffffabad;
    static final int RADIUS_SMALL = 4;
    static final int RADIUS_CONTROL = 6;
    static final int RADIUS_PANEL = 8;

    private final Context context;
    private final Handler main;
    private ArtworkLoader artwork;
    private JellyfinApi connection;
    private DisplayStyle display = new DisplayStyle(true);

    LibraryUi(Context context, Handler main) {
        this.context = context;
        this.main = main;
    }

    void useConnection(JellyfinApi client) {
        connection = client;
        if (artwork == null) artwork = new ArtworkLoader(context, main);
        else artwork.reset();
    }

    Context context() { return context; }
    boolean largeUi() { return display.large; }
    void setLargeUi(boolean large) { display = new DisplayStyle(large); }
    int size(int large, int standard) { return display.choose(large,standard); }
    int gridColumns(int width) { return display.columns(Math.round(width / context.getResources().getDisplayMetrics().density)); }

    int dp(int size) { return Math.round(context.getResources().getDisplayMetrics().density * size); }

    LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(!largeUi() && color == MUTED ? 0xffadb0b6 : color);
        view.setTextSize(size);
        if (bold) view.setTypeface(largeUi() ? Typeface.DEFAULT : Typeface.create("sans-serif-medium",Typeface.NORMAL), largeUi() ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }

    ImageView brandMark() {
        return brandGraphic(R.drawable.brand_mark);
    }

    ImageView toolbarBrandMark() {
        return brandGraphic(R.drawable.ic_home_brand);
    }

    private ImageView brandGraphic(int resource) {
        ImageView mark = new ImageView(context);
        mark.setImageResource(resource);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return mark;
    }

    GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    void actionable(View view, Runnable action) {
        view.setFocusable(true);
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(0x3059c7ed), null,
                rounded(Color.WHITE, RADIUS_CONTROL)));
        view.setOnClickListener(ignored -> action.run());
    }

    // Returning false on a tap preserves View's click, keyboard and accessibility handling.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    void scrollActionable(View view, Runnable action) {
        actionable(view, action);
        TapGesture gesture = new TapGesture(ViewConfiguration.get(context).getScaledTouchSlop());
        view.setOnTouchListener((target, event) -> {
            int type = event.getActionMasked();
            if (type == MotionEvent.ACTION_DOWN) {
                gesture.start(event.getX(), event.getY());
                return false;
            }
            if (type == MotionEvent.ACTION_CANCEL) {
                gesture.cancel();
                return false;
            }
            if (type == MotionEvent.ACTION_POINTER_DOWN || type == MotionEvent.ACTION_POINTER_UP) {
                gesture.cancel();
            } else if (type == MotionEvent.ACTION_MOVE || type == MotionEvent.ACTION_UP) {
                if (event.getPointerCount() != 1) gesture.cancel();
                for (int h = 0; h < event.getHistorySize(); h++) {
                    gesture.move(event.getHistoricalX(h), event.getHistoricalY(h));
                }
                gesture.move(event.getX(), event.getY());
            } else {
                return false;
            }
            if (!gesture.blocked()) return false;
            // Cancel View's pressed state and pending click, but leave parent scrolling intact.
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            try { target.onTouchEvent(cancel); }
            finally { cancel.recycle(); }
            return true;
        });
    }

    interface ItemAction { void open(JellyfinApi.Item item); }

    LinearLayout homeList(List<JellyfinApi.Item> items, boolean progress, int width, ItemAction details, ItemAction play) {
        LinearLayout list = column();
        for (int i = 0; i < items.size(); i++) {
            JellyfinApi.Item item = items.get(i);
            LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) bounds.topMargin = dp(20);
            list.addView(card(item, true, progress, true, width, () -> details.open(item), () -> play.open(item)), bounds);
        }
        return list;
    }

    void grid(LinearLayout target, List<JellyfinApi.Item> items, int availableWidth, ItemAction action) {
        appendGrid(target, items, availableWidth, 0, action);
    }

    void appendGrid(LinearLayout target, List<JellyfinApi.Item> items, int availableWidth, int start, ItemAction action) {
        if (start >= items.size()) return;
        int gap = dp(size(14,12));
        int columns = gridColumns(availableWidth);
        if (largeUi() && context.getResources().getConfiguration().screenWidthDp <= 355) columns = 2;
        int width = Math.max(1, (availableWidth - gap * (columns - 1)) / columns);
        LinearLayout row = start % columns == 0 ? null : (LinearLayout) target.getChildAt(target.getChildCount() - 1);
        for (int i = start; i < items.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(context);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
                params.bottomMargin = dp(size(26,21));
                target.addView(row, params);
            }
            JellyfinApi.Item item = items.get(i);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, -2);
            if (i % columns > 0) params.setMarginStart(gap);
            row.addView(card(item, false, false, false, width, () -> action.open(item), null), params);
        }
    }

    View feedCard(JellyfinApi.Item item, HomeFeed.Section section, int width, boolean elder,
                  ItemAction details, ItemAction play) {
        return card(item, elder || section != HomeFeed.Section.LATEST, section == HomeFeed.Section.RESUME,
                true, elder || section == HomeFeed.Section.RESUME, width, () -> details.open(item),
                section == HomeFeed.Section.LATEST ? null : () -> play.open(item));
    }

    private View card(JellyfinApi.Item item, boolean wide, boolean progress, boolean homeCard,
                      int width, Runnable action, Runnable playback) {
        return card(item,wide,progress,homeCard,homeCard && wide,width,action,playback);
    }

    private View card(JellyfinApi.Item item, boolean wide, boolean progress, boolean homeCard,
                      boolean resumeStyle, int width, Runnable action, Runnable playback) {
        int radius = resumeStyle ? RADIUS_PANEL : RADIUS_CONTROL;
        boolean latest = homeCard && playback == null;
        LinearLayout tile = column();
        tile.setTag(R.id.browse_item_id,item.id);
        FrameLayout cover = picture(item, wide, resumeStyle ? 0 : radius, wide, false, homeCard && !wide);
        int imageWidth = width;
        if (resumeStyle) {
            GradientDrawable surface = rounded(SURFACE, radius);
            surface.setStroke(dp(1), largeUi() ? LINE : 0x0cffffff);
            tile.setBackground(surface);
            tile.setClipToOutline(true);
            int border = dp(1);
            tile.setPadding(border, border, border, border);
            imageWidth -= 2 * border;
        } else {
            GradientDrawable outline = rounded(Color.TRANSPARENT, radius);
            outline.setStroke(dp(1), 0x18ffffff);
            cover.setForeground(outline);
        }
        int imageHeight = Math.max(1, imageWidth * (wide ? 9 : 24) / 16);
        tile.addView(cover, new LinearLayout.LayoutParams(-1, imageHeight));
        LinearLayout copy = tile;
        if (resumeStyle) {
            copy = column();
            copy.setPadding(dp(size(11,13)), dp(size(9,12)), dp(size(11,13)), dp(size(11,13)));
            tile.addView(copy);
        }
        String name = item.seriesName.isEmpty() ? item.title : item.seriesName;
        TextView title = label(name, resumeStyle ? size(24,16) : size(22,14), TEXT, true);
        if (resumeStyle) {
            android.text.SpannableString caption = new android.text.SpannableString(name
                    + (item.displayYear() > 0 ? "（" + item.displayYear() + "）" : ""));
            if (caption.length() > name.length()) {
                caption.setSpan(new android.text.style.RelativeSizeSpan((float) size(20,12) / size(24,16)), name.length(), caption.length(), 0);
                caption.setSpan(new android.text.style.ForegroundColorSpan(largeUi() ? MUTED : 0xffadb0b6), name.length(), caption.length(), 0);
                caption.setSpan(new android.text.style.StyleSpan(Typeface.NORMAL), name.length(), caption.length(), 0);
            }
            title.setText(caption);
            title.setSingleLine(true);
        }
        title.setMaxLines(resumeStyle || !largeUi() ? 1 : 2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        if (!resumeStyle) title.setPadding(0, dp(7), 0, 0);
        copy.addView(title);
        boolean showSeason = item.season > 0 && (!homeCard || item.season != 1);
        String episode = (showSeason ? "第 " + item.season + " 季" : "")
                + (item.index > 0 ? (showSeason ? " · " : "") + "第 " + item.index + " 集" : "");
        String episodeTitle = homeCard ? "" : episodeTitle(item);
        String itemType = item.collection ? "合集" : item.series ? "剧集" : "Movie".equals(item.type) ? "电影" : "";
        String year = item.collection ? item.childCount >= 0 ? item.childCount + " 项" : ""
                : item.year > 0 ? Integer.toString(item.year) : "";
        String subtitle = item.seriesName.isEmpty()
                ? itemType.isEmpty() ? year : year.isEmpty() ? itemType : itemType + " · " + year
                : episodeTitle.isEmpty() ? episode
                : episode.isEmpty() ? episodeTitle : episode + " · " + episodeTitle;
        if (latest && !wide && item.seriesName.isEmpty()) subtitle=year;
        if (!resumeStyle && !subtitle.isEmpty()) {
            TextView info = label(subtitle, size(17,12), MUTED, false);
            info.setMaxLines(2);
            info.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(info);
        }
        if (resumeStyle) {
            View shade = new View(context);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] { Color.TRANSPARENT, 0xe805090c }));
            cover.addView(shade, new FrameLayout.LayoutParams(-1, Math.round(imageHeight * 0.8f), Gravity.BOTTOM));
            if (progress && item.durationMs > 0) positionBar(cover, item.resumeMs, item.durationMs);
            String watchTime = time(item.resumeMs) + (item.durationMs > 0 ? " / " + time(item.durationMs) : "");
            if (progress) {
            TextView elapsed = label(watchTime, size(17,12), TEXT, false);
            elapsed.setSingleLine(true);
            elapsed.setEllipsize(TextUtils.TruncateAt.END);
            elapsed.setFontFeatureSettings("'tnum'");
            elapsed.setShadowLayer(dp(2), 0, dp(1), 0xcc000000);
            FrameLayout.LayoutParams timeBounds = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);
            timeBounds.setMarginStart(dp(12));
            timeBounds.setMarginEnd(dp(68));
            timeBounds.bottomMargin = dp(20);
            cover.addView(elapsed, timeBounds);
            }
            if (!item.seriesName.isEmpty() && item.index > 0) {
                TextView episodeLabel = label((item.season > 1 ? "第" + item.season + "季 " : "")
                        + "第" + item.index + "集", size(20,13), TEXT, true);
                episodeLabel.setSingleLine(true);
                episodeLabel.setTag("home-episode");
                episodeLabel.setEllipsize(TextUtils.TruncateAt.END);
                episodeLabel.setShadowLayer(dp(2), 0, dp(1), 0xcc000000);
                FrameLayout.LayoutParams episodeBounds = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);
                episodeBounds.setMargins(dp(12), 0, dp(latest?12:68), dp(latest?12:progress ? size(54,42) : size(22,17)));
                cover.addView(episodeLabel, episodeBounds);
            }
            TextView type = label(item.collection ? "合集" : item.series || !item.seriesName.isEmpty() ? "剧集" : "电影", size(18,11), TEXT, false);
            type.setTag("home-type");
            type.setPadding(dp(9), dp(3), dp(9), dp(3));
            type.setBackground(rounded(0xb0101010, RADIUS_SMALL));
            FrameLayout.LayoutParams typeBounds = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
            typeBounds.setMargins(dp(12), dp(12), dp(12), 0);
            cover.addView(type, typeBounds);
            tile.setContentDescription("查看详情 " + name
                    + (subtitle.isEmpty() ? "" : "，" + subtitle)
                    + (progress ? "，已观看 " + watchTime : ""));
        }
        if (latest && item.series && item.childCount > 1) {
            TextView count=numberLabel();count.setText(countText(item.childCount));
            count.setTag("latest-count");count.setGravity(Gravity.CENTER);count.setIncludeFontPadding(false);
            count.setBackground(rounded(ACCENT,100));count.setElevation(dp(2));
            count.setContentDescription("本次分组包含 "+item.childCount+" 集");
            int diameter=dp(size(30,20));
            FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(diameter,diameter,Gravity.TOP|(largeUi()?Gravity.START:Gravity.END));
            bounds.setMargins(dp(size(12,3)),dp(size(12,3)),dp(size(12,3)),0);
            cover.addView(count,bounds);
        }
        if (!homeCard) {
            PosterBadge badge = new PosterBadge();
            cover.addView(badge, posterBadgeBounds());
            badge.bind(item);
        }
        if(homeCard && playback != null) addResumeIcon(cover, progress ? "继续观看 " + name : "播放 " + name, playback, !resumeStyle);
        scrollActionable(tile, action);
        return tile;
    }

    static String episodeTitle(JellyfinApi.Item item) {
        if (item.index <= 0) return item.title;
        String prefix = "第\\s*" + item.index + "\\s*集(?:\\s*[·：:、.-]\\s*|\\s+|$)";
        return item.title.replaceFirst("^(?:" + prefix + ")+", "");
    }

    FrameLayout picture(JellyfinApi.Item item, boolean wide) {
        return picture(item, wide, RADIUS_SMALL, false, false);
    }

    static String artworkKey(JellyfinApi.Item item, boolean wide, boolean preferSeriesBackdrop, boolean originalWidth) {
        String series = preferSeriesBackdrop ? item.seriesBackdropId : "";
        boolean backdrop = !series.isEmpty() || wide && item.hasBackdrop;
        String owner = !series.isEmpty() ? series : backdrop || item.hasPoster ? item.id : item.seriesId;
        String revision = !series.isEmpty() ? item.seriesBackdropTag : backdrop ? item.backdropTag : item.posterTag;
        return owner + (backdrop ? ":backdrop" : ":primary")
                + (originalWidth ? ":original:" + (wide ? "wide" : "portrait") : backdrop ? ":640" : ":420")
                + ":" + revision;
    }

    private FrameLayout picture(JellyfinApi.Item item, boolean wide, int radius,
                                boolean preferSeriesBackdrop, boolean originalWidth) {
        return picture(item,wide,radius,preferSeriesBackdrop,originalWidth,false);
    }

    private FrameLayout picture(JellyfinApi.Item item, boolean wide, int radius,
                                boolean preferSeriesBackdrop, boolean originalWidth, boolean preferSeriesPoster) {
        FrameLayout cover = new FrameLayout(context);
        cover.setBackground(rounded(PANEL, radius));
        cover.setClipToOutline(true);
        ImageView image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        cover.addView(image, new FrameLayout.LayoutParams(-1, -1));
        if(preferSeriesPoster && "Episode".equals(item.type) && !item.seriesId.isEmpty() && connection != null) {
            JellyfinApi client=connection;
            String key=item.seriesId+":primary:420:"+item.seriesPosterTag;
            // Series identity/tag already arrived in the list; this performs only an image request.
            if(item.hasPoster) artwork.bind(image,key,false,(width,height) -> client.primary(item.seriesId),
                    artworkKey(item,false,false,false),(width,height) -> client.primary(item.id));
            else artwork.bind(image,key,false,(width,height) -> client.primary(item.seriesId));
        } else bindPicture(image, item, wide, preferSeriesBackdrop, originalWidth);
        return cover;
    }

    void bindPersonPicture(ImageView image, CastMember person) {
        if (artwork != null) artwork.unbind(image);
        JellyfinApi client=connection;
        if (artwork != null && client != null && person.hasPortrait()) {
            artwork.bind(image,"person:" + person.id + ":" + person.imageTag + ":420",false,
                    (width,height) -> client.personImage(person));
        }
    }

    private void bindPicture(ImageView image, JellyfinApi.Item item, boolean wide,
                             boolean preferSeriesBackdrop, boolean originalWidth) {
        if (artwork != null) artwork.unbind(image);
        JellyfinApi client = connection;
        String seriesBackdropId = preferSeriesBackdrop ? item.seriesBackdropId : "";
        if (client != null && (item.hasPoster || item.hasBackdrop && wide || !item.seriesId.isEmpty())) {
            String cacheKey = artworkKey(item, wide, preferSeriesBackdrop, originalWidth);
            if (seriesBackdropId.isEmpty()) {
                artwork.bind(image, cacheKey, originalWidth, (width, height) ->
                        client.artwork(item, wide, "", originalWidth, width, height));
            } else {
                // Shared series artwork and an episode-specific fallback must never share a cache entry.
                artwork.bind(image, cacheKey, originalWidth, (width, height) ->
                                client.backdrop(seriesBackdropId, originalWidth, width, height),
                        artworkKey(item, wide, false, originalWidth), (width, height) ->
                                client.artwork(item, wide, "", originalWidth, width, height));
            }
        }
    }

    /** A persistent card: only its content and image binding change during recycling. */
    private static String countText(int count){return count>99?"99+":Integer.toString(count);}
    private TextView numberLabel(){
        TextView count=label("",size(16,11),Color.WHITE,false);
        count.setGravity(Gravity.CENTER);count.setIncludeFontPadding(false);
        count.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return count;
    }
    private FrameLayout.LayoutParams posterBadgeBounds(){
        int diameter=dp(size(30,20));
        FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(diameter,diameter,Gravity.TOP|Gravity.END);
        bounds.setMargins(dp(size(5,3)),dp(size(5,3)),dp(size(5,3)),0);return bounds;
    }
    private final class PosterBadge extends FrameLayout {
        final TextView count=numberLabel();
        final ImageView completed=new ImageView(context);
        PosterBadge(){
            super(context);setTag("poster-indicator");setBackground(rounded(ACCENT,100));setElevation(dp(2));
            count.setTag("poster-count");addView(count,new FrameLayout.LayoutParams(-1,-1));
            completed.setTag("series-completed");completed.setImageResource(R.drawable.ic_watched);
            int inset=dp(size(5,3));completed.setPadding(inset,inset,inset,inset);
            addView(completed,new FrameLayout.LayoutParams(-1,-1));clear();
        }
        void clear(){setVisibility(View.GONE);setContentDescription(null);count.setText("");count.setVisibility(View.GONE);completed.setVisibility(View.GONE);}
        void bind(JellyfinApi.Item item) {
            clear();
            if (item.collection && item.childCount >= 0) {
                showCount(item.childCount, "合集包含 " + item.childCount + " 项");
            } else if (item.series && item.unplayedItemCount > 0) {
                showCount(item.unplayedItemCount, "未看 " + item.unplayedItemCount + " 集");
            } else if (item.series && item.unplayedItemCount == 0 && item.played) {
                completed.setVisibility(View.VISIBLE);
                setVisibility(View.VISIBLE);
                setContentDescription("已全部看完");
            }
        }

        private void showCount(int value, String description) {
            count.setText(countText(value));
            count.setVisibility(View.VISIBLE);
            setVisibility(View.VISIBLE);
            setContentDescription(description);
        }
    }
    final class PosterCard {
        final LinearLayout view = column();
        final ImageView image = new ImageView(context);
        final TextView title = label("", size(22,14), TEXT, true);
        final TextView info = label("", size(17,12), MUTED, false);
        final PosterBadge indicator = new PosterBadge();
        PosterCard(int width) {
            FrameLayout cover = new FrameLayout(context);
            cover.setBackground(rounded(PANEL, RADIUS_CONTROL));
            cover.setClipToOutline(true);
            GradientDrawable outline = rounded(Color.TRANSPARENT, RADIUS_CONTROL);
            outline.setStroke(dp(1), 0x18ffffff);
            cover.setForeground(outline);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cover.addView(image, new FrameLayout.LayoutParams(-1, -1));
            cover.addView(indicator,posterBadgeBounds());
            view.addView(cover, new LinearLayout.LayoutParams(-1, Math.max(1, width * 24 / 16)));
            title.setPadding(0, dp(7), 0, 0);
            title.setMaxLines(largeUi() ? 2 : 1); title.setEllipsize(TextUtils.TruncateAt.END);
            info.setMaxLines(largeUi() ? 2 : 1); info.setEllipsize(TextUtils.TruncateAt.END);
            view.addView(title); view.addView(info);
        }
        void bind(JellyfinApi.Item item, Runnable action) {
            indicator.bind(item);
            view.setTag(R.id.browse_item_id,item.id);
            title.setText(item.seriesName.isEmpty() ? item.title : item.seriesName);
            boolean season = item.season > 0;
            String episode = (season ? "第 " + item.season + " 季" : "")
                    + (item.index > 0 ? (season ? " · " : "") + "第 " + item.index + " 集" : "");
            String name = episodeTitle(item);
            String type = item.collection ? "合集" : item.series ? "剧集" : "Movie".equals(item.type) ? "电影" : "";
            String year = item.collection ? item.childCount >= 0 ? item.childCount + " 项" : ""
                    : item.year > 0 ? Integer.toString(item.year) : "";
            String caption = item.seriesName.isEmpty() ? type.isEmpty() ? year : year.isEmpty() ? type : type + " · " + year
                    : name.isEmpty() ? episode : episode.isEmpty() ? name : episode + " · " + name;
            info.setText(caption); info.setVisibility(caption.isEmpty() ? View.GONE : View.VISIBLE);
            scrollActionable(view, action);
            bindPicture(image, item, false, false, false);
        }
        void unbind() {
            indicator.clear();
            if (artwork != null) artwork.unbind(image);
            else image.setImageDrawable(null);
            view.setOnClickListener(null); view.setOnTouchListener(null);
        }
    }

    FrameLayout hero(JellyfinApi.Item item) {
        FrameLayout cover = picture(item, true, 0, false, true);
        cover.setForeground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { 0x00202020, 0x40101010, largeUi() ? PANEL : BACKGROUND }));
        return cover;
    }

    FrameLayout playbackBackdrop(JellyfinApi.Item item) {
        return picture(item, true, 0, true, false);
    }

    FrameLayout detailPoster(JellyfinApi.Item item) {
        FrameLayout poster = picture(item, false, RADIUS_CONTROL, false, true);
        poster.setElevation(dp(5));
        return poster;
    }

    private void addResumeIcon(FrameLayout cover, String description, Runnable action, boolean compact) {
        FrameLayout hit = new FrameLayout(context);
        hit.setContentDescription(description);
        ImageView play = new ImageView(context);
        play.setImageResource(R.drawable.ic_quick_play);
        play.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        GradientDrawable badge = rounded(0x80101010, 22);
        badge.setStroke(dp(1), 0x38ffffff);
        play.setBackground(badge);
        int diameter=dp(compact ? 26 : size(44,34));
        hit.addView(play, new FrameLayout.LayoutParams(diameter, diameter, Gravity.CENTER));
        FrameLayout.LayoutParams bounds = new FrameLayout.LayoutParams(dp(size(56,48)), dp(size(56,48)), Gravity.BOTTOM | Gravity.END);
        bounds.setMarginEnd(dp(6));
        bounds.bottomMargin = dp(compact ? 0 : 14);
        cover.addView(hit, bounds);
        scrollActionable(hit, action);
    }

    void releasePictures(View view) {
        if(view instanceof ImageView && artwork != null) { artwork.unbind((ImageView)view); ((ImageView)view).setImageDrawable(null); }
        if(view instanceof android.view.ViewGroup) for(int i=0;i<((android.view.ViewGroup)view).getChildCount();i++)
            releasePictures(((android.view.ViewGroup)view).getChildAt(i));
    }

    private void positionBar(FrameLayout frame, long position, long duration) {
        FrameLayout.LayoutParams bounds = new FrameLayout.LayoutParams(-1, dp(size(6,3)), Gravity.BOTTOM);
        bounds.setMargins(dp(12), 0, dp(12), dp(9));
        frame.addView(watchProgress(position, duration, 0x60ffffff), bounds);
    }

    ProgressBar watchProgress(long position, long duration) {
        return watchProgress(position, duration, 0xff5a5a5a);
    }

    private ProgressBar watchProgress(long position, long duration, int trackColor) {
        ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        LayerDrawable layers = new LayerDrawable(new Drawable[] { new ProgressTrackDrawable(trackColor) });
        layers.setId(0, android.R.id.progress);
        bar.setProgressDrawable(layers);
        bar.setMax(1000);
        bar.setProgress((int) Math.min(1000, Math.max(0, Math.round(1000.0 * position / duration))));
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return bar;
    }

    private static final class ProgressTrackDrawable extends Drawable {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private final Path clip = new Path();
        private float gradLeft = -1f, gradRight = -1f;

        ProgressTrackDrawable(int trackColor) {
            track.setColor(trackColor);
        }

        @Override protected boolean onLevelChange(int level) {
            invalidateSelf();
            return true;
        }

        @Override public void draw(Canvas canvas) {
            Rect rect = getBounds();
            if (rect.width() <= 0 || rect.height() <= 0) return;
            bounds.set(rect);
            float radius = bounds.height() / 2f;
            canvas.drawRoundRect(bounds, radius, radius, track);
            float ratio = Math.max(0f, Math.min(1f, getLevel() / 10000f));
            if (ratio <= 0f) return;
            float right = bounds.left + bounds.width() * ratio;
            float end = Math.max(bounds.left + 1f, right);
            if (gradLeft != bounds.left || gradRight != end) {
                fill.setShader(new LinearGradient(bounds.left, 0f, end, 0f,
                        PROGRESS_GRADIENT, PROGRESS_STOPS, Shader.TileMode.CLAMP));
                gradLeft = bounds.left;
                gradRight = end;
            }
            int save = canvas.save();
            clip.rewind();
            clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
            canvas.clipPath(clip);
            canvas.drawRoundRect(bounds.left, bounds.top, right, bounds.bottom, radius, radius, fill);
            canvas.restoreToCount(save);
        }

        @Override public void setAlpha(int alpha) {
            track.setAlpha(alpha);
            fill.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter filter) {
            track.setColorFilter(filter);
            fill.setColorFilter(filter);
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    static String time(long milliseconds) {
        long seconds = milliseconds / 1000;
        long minutes = seconds / 60;
        if (minutes >= 60) return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", minutes / 60, minutes % 60, seconds % 60);
        return String.format(java.util.Locale.ROOT, "%d:%02d", minutes, seconds % 60);
    }

    void close() {
        connection = null;
        if (artwork != null) artwork.close();
    }
}
