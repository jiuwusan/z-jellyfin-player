package cn.jiuwusan.jellyfin.player;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.ui.TimeBar;
import java.util.concurrent.CopyOnWriteArraySet;

/** Horizontal playback seek bar with a sky-blue to ice-cyan gradient played track. */
@UnstableApi
final class GradientTimeBar extends View implements TimeBar {
    private static final int UNPLAYED_COLOR = 0x60ffffff;
    private static final int BUFFERED_COLOR = 0x9affffff;
    private static final int SCRUBBER_COLOR = 0xffe2f8ff;
    private static final int SCRUBBER_GLOW = 0x4445e0f5;

    private final CopyOnWriteArraySet<OnScrubListener> listeners = new CopyOnWriteArraySet<>();
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bufferedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint playedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scrubberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final Path clipPath = new Path();

    private final float barHeight;
    private final float scrubberRadius;
    private final float draggedRadius;
    private final float edgePadding;

    private long duration = C.TIME_UNSET;
    private long position;
    private long bufferedPosition;
    private long scrubPosition;
    private long keyTimeIncrement = 5_000;
    private int keyCountIncrement = 20;
    private boolean scrubbing;

    private float gradientLeft = -1f;
    private float gradientRight = -1f;

    GradientTimeBar(Context context, boolean large) {
        super(context);
        float density = context.getResources().getDisplayMetrics().density;
        barHeight = density * (large ? 5f : 3.5f);
        scrubberRadius = density * (large ? 7.5f : 5.5f);
        draggedRadius = density * (large ? 9.5f : 7.5f);
        edgePadding = large ? 0f : draggedRadius;

        trackPaint.setColor(UNPLAYED_COLOR);
        bufferedPaint.setColor(BUFFERED_COLOR);
        scrubberPaint.setColor(SCRUBBER_COLOR);
        glowPaint.setColor(SCRUBBER_GLOW);
        setFocusable(true);
    }

    @Override public void addListener(OnScrubListener listener) { listeners.add(listener); }
    @Override public void removeListener(OnScrubListener listener) { listeners.remove(listener); }

    @Override public void setKeyTimeIncrement(long time) {
        keyTimeIncrement = time > 0 ? time : C.TIME_UNSET;
    }

    @Override public void setKeyCountIncrement(int count) {
        keyCountIncrement = count > 0 ? count : 20;
        keyTimeIncrement = C.TIME_UNSET;
    }

    @Override public void setPosition(long position) {
        if (this.position == position) return;
        this.position = position;
        if (!scrubbing) invalidate();
    }

    @Override public void setBufferedPosition(long bufferedPosition) {
        if (this.bufferedPosition == bufferedPosition) return;
        this.bufferedPosition = bufferedPosition;
        invalidate();
    }

    @Override public void setDuration(long duration) {
        if (this.duration == duration) return;
        this.duration = duration;
        if (scrubbing && duration == C.TIME_UNSET) stopScrubbing(true);
        invalidate();
    }

    @Override public long getPreferredUpdateDelay() {
        float width = Math.max(1f, getWidth() - getPaddingLeft() - getPaddingRight() - 2f * edgePadding);
        return duration <= 0 || duration == C.TIME_UNSET ? Long.MAX_VALUE : Math.max(1L, Math.round(duration / width));
    }

    @Override public void setAdGroupTimesMs(long[] adGroupTimesMs, boolean[] playedAdGroups, int adGroupCount) { }

    @Override public void setEnabled(boolean enabled) {
        boolean changed = isEnabled() != enabled;
        super.setEnabled(enabled);
        if (scrubbing && !enabled) stopScrubbing(true);
        if (changed) invalidate();
    }

    private float barLeft() { return getPaddingLeft() + edgePadding; }
    private float barRight() { return Math.max(barLeft(), getWidth() - getPaddingRight() - edgePadding); }

    private long positionForX(float x) {
        if (duration <= 0 || duration == C.TIME_UNSET) return 0;
        float left = barLeft();
        float width = barRight() - left;
        if (width <= 0) return 0;
        float ratio = Math.max(0f, Math.min(1f, (x - left) / width));
        return Math.round(ratio * duration);
    }

    private void startScrubbing(long target) {
        scrubbing = true;
        scrubPosition = target;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        for (OnScrubListener listener : listeners) listener.onScrubStart(this, scrubPosition);
        invalidate();
    }

    private void moveScrubbing(long target) {
        if (scrubPosition == target) return;
        scrubPosition = target;
        for (OnScrubListener listener : listeners) listener.onScrubMove(this, scrubPosition);
        invalidate();
    }

    private void stopScrubbing(boolean canceled) {
        if (!scrubbing) return;
        scrubbing = false;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        if (!canceled) position = scrubPosition;
        for (OnScrubListener listener : listeners) listener.onScrubStop(this, scrubPosition, canceled);
        invalidate();
    }

    @Override @android.annotation.SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || duration <= 0 || duration == C.TIME_UNSET) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startScrubbing(positionForX(event.getX()));
                return true;
            case MotionEvent.ACTION_MOVE:
                if (scrubbing) {
                    moveScrubbing(positionForX(event.getX()));
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
                if (scrubbing) {
                    scrubPosition = positionForX(event.getX());
                    stopScrubbing(false);
                    return true;
                }
                return false;
            case MotionEvent.ACTION_CANCEL:
                if (scrubbing) {
                    stopScrubbing(true);
                    return true;
                }
                return false;
            default:
                return false;
        }
    }

    private long positionIncrement() {
        if (keyTimeIncrement != C.TIME_UNSET) return keyTimeIncrement;
        if (duration <= 0 || duration == C.TIME_UNSET) return 0;
        return Math.max(1L, duration / keyCountIncrement);
    }

    private boolean scrubRelative(long delta) {
        if (!isEnabled() || duration <= 0 || duration == C.TIME_UNSET || delta == 0) return false;
        long base = scrubbing ? scrubPosition : position;
        long next = Math.max(0L, Math.min(duration, base + delta));
        if (next == base) return false;
        if (!scrubbing) startScrubbing(next);
        else moveScrubbing(next);
        stopScrubbing(false);
        return true;
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (isEnabled()) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (scrubRelative(-positionIncrement())) return true;
            } else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (scrubRelative(positionIncrement())) return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override public void onInitializeAccessibilityEvent(AccessibilityEvent event) {
        super.onInitializeAccessibilityEvent(event);
        event.setClassName("android.widget.SeekBar");
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        if (isEnabled() && duration > 0 && duration != C.TIME_UNSET) {
            info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        }
    }

    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        if (super.performAccessibilityAction(action, args)) return true;
        if (!isEnabled() || duration <= 0 || duration == C.TIME_UNSET) return false;
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) return scrubRelative(-positionIncrement());
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) return scrubRelative(positionIncrement());
        return false;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float left = barLeft();
        float right = barRight();
        float width = right - left;
        if (width <= 0) return;

        float centerY = getPaddingTop() + (getHeight() - getPaddingTop() - getPaddingBottom()) / 2f;
        float top = centerY - barHeight / 2f;
        float bottom = centerY + barHeight / 2f;
        float radius = barHeight / 2f;

        trackRect.set(left, top, right, bottom);
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

        if (duration <= 0 || duration == C.TIME_UNSET) return;

        long activePos = scrubbing ? scrubPosition : position;
        float playedRatio = Math.max(0f, Math.min(1f, (float) activePos / duration));
        float bufferedRatio = Math.max(playedRatio, Math.max(0f, Math.min(1f, (float) bufferedPosition / duration)));
        float playedX = left + width * playedRatio;
        float bufferedX = left + width * bufferedRatio;

        int save = canvas.save();
        clipPath.rewind();
        clipPath.addRoundRect(trackRect, radius, radius, Path.Direction.CW);
        canvas.clipPath(clipPath);
        if (bufferedX > left) {
            canvas.drawRoundRect(left, top, bufferedX, bottom, radius, radius, bufferedPaint);
        }
        if (playedX > left) {
            float end = Math.max(left + 1f, playedX);
            if (gradientLeft != left || gradientRight != end) {
                playedPaint.setShader(new LinearGradient(left, 0f, end, 0f,
                        LibraryUi.PROGRESS_GRADIENT, LibraryUi.PROGRESS_STOPS, Shader.TileMode.CLAMP));
                gradientLeft = left;
                gradientRight = end;
            }
            canvas.drawRoundRect(left, top, playedX, bottom, radius, radius, playedPaint);
        }
        canvas.restoreToCount(save);

        if (isEnabled()) {
            float dot = scrubbing ? draggedRadius : scrubberRadius;
            canvas.drawCircle(playedX, centerY, dot * 1.45f, glowPaint);
            canvas.drawCircle(playedX, centerY, dot, scrubberPaint);
        }
    }
}
