package com.fr3ts0n.ecu.gui.androbd;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import java.text.DecimalFormat;
import java.util.IllegalFormatException;
import java.util.Locale;

/** An instrument with an animated scale and an instantaneous, unclamped digital reading. */
public final class InstrumentView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();
    private final ValueAnimator sweep = new ValueAnimator();
    private final DecimalFormat endpoint = new DecimalFormat("0.#");
    private final Typeface digits = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final int ink, muted, track;
    private float min, max, fraction;
    private int accent;
    private boolean digital, motion, warning;
    private float lowLimit, highLimit;

    void configure(boolean digital, boolean motion, float lowLimit, float highLimit) {
        this.digital = digital;
        this.motion = motion;
        this.lowLimit = lowLimit;
        this.highLimit = highLimit;
        requestLayout();
    }
    private String units = "", format, reading = "—", low = "", high = "";

    public InstrumentView(Context context, AttributeSet attrs) {
        super(context, attrs);
        ink = context.getColor(R.color.ink);
        muted = context.getColor(R.color.muted);
        track = context.getColor(R.color.stroke);
        paint.setTextAlign(Paint.Align.CENTER);
        sweep.setDuration(160);
        sweep.addUpdateListener(animation -> {
            fraction = (float) animation.getAnimatedValue();
            invalidate();
        });
    }

    void bind(float min, float max, String units, String format, int accent, Number value) {
        this.min = min;
        this.max = max;
        this.units = units == null ? "" : units;
        this.format = format;
        this.accent = accent;
        low = endpoint.format(min);
        high = endpoint.format(max);
        update(value, false);
    }

    void update(Number value, boolean animate) {
        sweep.cancel();
        boolean valid = value != null && !Float.isNaN(value.floatValue()) && !Float.isInfinite(value.floatValue());
        float next = valid && max > min ? Math.max(0, Math.min(1, (value.floatValue() - min) / (max - min))) : 0;
        try {
            reading = !valid ? "—" : format == null ? value.toString()
                    : String.format(Locale.getDefault(), format, value.floatValue());
        } catch (IllegalFormatException ex) {
            reading = value.toString();
        }
        warning = valid && (value.floatValue() < lowLimit || value.floatValue() > highLimit);
        setContentDescription((warning ? getContext().getString(R.string.warning_limit) + " " : "") + reading + " " + units);
        if (motion && !digital && animate && isShown() && next != fraction) {
            sweep.setFloatValues(fraction, next);
            sweep.start();
        } else fraction = next;
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        sweep.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(width, resolveSize(Math.round(Math.min(width, 340 * getResources().getDisplayMetrics().density) * (digital ? 0.53f : 0.81f)), heightSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = Math.min(getWidth(), 340 * getResources().getDisplayMetrics().density);
        canvas.translate((getWidth() - w) / 2, 0);
        float x = w / 2, y = w * 0.49f, r = w * 0.425f;
        int valueColor = warning ? getContext().getColor(R.color.caution) : ink;
        String display = warning ? "! " + reading : reading;
        if (digital) {
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(digits);
            paint.setColor(valueColor);
            drawLabel(canvas, display, x, w * 0.32f, w * 0.235f, w * 0.96f);
            paint.setColor(muted);
            drawLabel(canvas, units, x, w * 0.47f, w * 0.09f, w * 0.9f);
            return;
        }
        arc.set(x - r, y - r, x + r, y + r);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(w * 0.042f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(track);
        canvas.drawArc(arc, 150, 240, false, paint);
        paint.setColor(warning ? valueColor : accent);
        if (fraction > 0) canvas.drawArc(arc, 150, 240 * fraction, false, paint);
        canvas.save();
        canvas.rotate(-120, x, y);
        paint.setStrokeWidth(w * 0.006f);
        for (int i = 0; i <= 40; i++) {
            paint.setColor(i % 5 == 0 ? muted : track);
            canvas.drawLine(x, y - w * 0.37f, x, y - w * (i % 5 == 0 ? 0.327f : 0.35f), paint);
            canvas.rotate(6, x, y);
        }
        canvas.restore();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(valueColor);
        paint.setTypeface(digits);
        drawLabel(canvas, display, x, y, w * 0.19f, w * 0.62f);
        paint.setTypeface(Typeface.DEFAULT);
        paint.setColor(muted);
        drawLabel(canvas, units, x, y + w * 0.115f, w * 0.08f, w * 0.56f);
        drawLabel(canvas, low, w * 0.15f, w * 0.785f, w * 0.064f, w * 0.29f);
        drawLabel(canvas, high, w * 0.85f, w * 0.785f, w * 0.064f, w * 0.29f);
    }

    private void drawLabel(Canvas canvas, String label, float x, float y, float size, float width) {
        paint.setTextSize(size);
        float measured = paint.measureText(label);
        if (measured > width) paint.setTextSize(size * width / measured);
        canvas.drawText(label, x, y, paint);
    }
}
