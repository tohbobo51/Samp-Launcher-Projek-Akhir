package com.xyron.game.main.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom Canvas radial pie menu (gaya Monarchy / FiveM RP) dengan sektor gelap transparan,
 * highlight merah tua pada sektor aktif, ikon garis putih, label di bawah ikon,
 * pill judul atas, dan tombol tutup (X) bulat putih di tengah.
 */
public class RadialWheelView extends View {

    public static class WheelItem {
        public final String id;
        public final String label;
        public final String title;
        public final String icon;

        public WheelItem(String id, String label, String title, String icon) {
            this.id = id;
            this.label = label;
            this.title = title;
            this.icon = icon;
        }
    }

    public interface Listener {
        void onItemSelected(WheelItem item);
        void onCloseRequested();
    }

    private final List<WheelItem> items = new ArrayList<>();
    private int activeIndex = -1;
    private Listener listener;

    private final Paint sectorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sectorActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint closeCirclePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint closeIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path wedgePath = new Path();
    private final RectF outerRect = new RectF();
    private final RectF innerRect = new RectF();
    private final RectF pillRect = new RectF();

    private float cx;
    private float cy;
    private float outerR;
    private float innerR;
    private float closeR;
    private float density;

    public RadialWheelView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;

        sectorPaint.setColor(0xB81E2128);
        sectorPaint.setStyle(Paint.Style.FILL);

        sectorActivePaint.setColor(0xECE11D48);
        sectorActivePaint.setStyle(Paint.Style.FILL);

        dividerPaint.setColor(0x38FFFFFF);
        dividerPaint.setStyle(Paint.Style.STROKE);
        dividerPaint.setStrokeWidth(1.5f * density);

        innerRingPaint.setColor(0x99FFFFFF);
        innerRingPaint.setStyle(Paint.Style.STROKE);
        innerRingPaint.setStrokeWidth(2.2f * density);

        closeCirclePaint.setColor(0xFFF8FAFC);
        closeCirclePaint.setStyle(Paint.Style.FILL);

        closeIconPaint.setColor(0xFF15181E);
        closeIconPaint.setStyle(Paint.Style.STROKE);
        closeIconPaint.setStrokeCap(Paint.Cap.ROUND);
        closeIconPaint.setStrokeWidth(2.4f * density);

        iconPaint.setColor(Color.WHITE);
        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);

        pillBgPaint.setColor(0xE014171D);
        pillBgPaint.setStyle(Paint.Style.FILL);

        pillTextPaint.setColor(Color.WHITE);
        pillTextPaint.setTextAlign(Paint.Align.CENTER);
        pillTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        labelPaint.setColor(0xFFF1F5F9);
        labelPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<WheelItem> newItems, int defaultActive) {
        items.clear();
        items.addAll(newItems);
        activeIndex = (defaultActive >= 0 && defaultActive < items.size()) ? defaultActive : -1;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        cx = w * 0.5f;
        cy = h * 0.52f;
        float minDim = Math.min(w, h);
        outerR = minDim * 0.36f;
        innerR = outerR * 0.36f;
        closeR = outerR * 0.145f;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (items.isEmpty()) return;

        // Subtle dim backdrop so white icons pop cleanly over bright streets
        canvas.drawColor(0x36000000);

        int count = items.size();
        float sweep = 360f / count;
        float gap = 1.6f;

        // Top active title pill
        if (activeIndex >= 0 && activeIndex < count) {
            String title = items.get(activeIndex).title.toUpperCase();
            pillTextPaint.setTextSize(outerR * 0.088f);
            float tw = pillTextPaint.measureText(title);
            float ph = outerR * 0.19f;
            float py = Math.max(density * 14f, cy - outerR - ph * 1.45f);
            pillRect.set(cx - tw * 0.5f - outerR * 0.11f, py, cx + tw * 0.5f + outerR * 0.11f, py + ph);
            canvas.drawRoundRect(pillRect, ph * 0.5f, ph * 0.5f, pillBgPaint);
            Paint.FontMetrics fm = pillTextPaint.getFontMetrics();
            canvas.drawText(title, cx, pillRect.centerY() - (fm.ascent + fm.descent) * 0.5f, pillTextPaint);
        }

        // Draw pie wedges
        for (int i = 0; i < count; i++) {
            boolean active = (i == activeIndex);
            float rOut = active ? outerR * 1.07f : outerR;
            float startAngle = -90f - sweep * 0.5f + i * sweep + gap * 0.5f;
            float drawSweep = sweep - gap;

            outerRect.set(cx - rOut, cy - rOut, cx + rOut, cy + rOut);
            innerRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR);

            wedgePath.reset();
            wedgePath.arcTo(outerRect, startAngle, drawSweep, true);
            wedgePath.arcTo(innerRect, startAngle + drawSweep, -drawSweep, false);
            wedgePath.close();

            canvas.drawPath(wedgePath, active ? sectorActivePaint : sectorPaint);
            canvas.drawPath(wedgePath, dividerPaint);

            // Icon + label at midpoint of wedge
            float midDeg = -90f + i * sweep;
            double midRad = Math.toRadians(midDeg);
            float itemR = (innerR + outerR) * (active ? 0.525f : 0.51f);
            float ix = cx + (float) Math.cos(midRad) * itemR;
            float iy = cy + (float) Math.sin(midRad) * itemR;

            float iconSize = outerR * 0.088f;
            drawVectorIcon(canvas, items.get(i).icon, ix, iy - iconSize * 0.55f, iconSize);

            labelPaint.setTextSize(outerR * (count >= 7 ? 0.068f : 0.076f));
            int maxLabelW = (int) (outerR * 0.52f);
            StaticLayout sl;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                sl = StaticLayout.Builder.obtain(
                                items.get(i).label, 0, items.get(i).label.length(), labelPaint, maxLabelW)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setMaxLines(2)
                        .setIncludePad(false)
                        .build();
            } else {
                sl = new StaticLayout(
                        items.get(i).label, labelPaint, maxLabelW,
                        Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
            }
            canvas.save();
            canvas.translate(ix - maxLabelW * 0.5f, iy + iconSize * 0.65f);
            sl.draw(canvas);
            canvas.restore();
        }

        // White inner ring accent
        canvas.drawCircle(cx, cy, innerR * 0.92f, innerRingPaint);

        // Center white X close button
        canvas.drawCircle(cx, cy, closeR, closeCirclePaint);
        float xr = closeR * 0.32f;
        canvas.drawLine(cx - xr, cy - xr, cx + xr, cy + xr, closeIconPaint);
        canvas.drawLine(cx + xr, cy - xr, cx - xr, cy + xr, closeIconPaint);
    }

    private void drawVectorIcon(Canvas c, String type, float x, float y, float s) {
        iconPaint.setStrokeWidth(Math.max(1.8f, s * 0.14f));
        RectF r = new RectF();
        switch (type) {
            case "phone":
                r.set(x - s * 0.55f, y - s * 0.95f, x + s * 0.55f, y + s * 0.95f);
                c.drawRoundRect(r, s * 0.2f, s * 0.2f, iconPaint);
                c.drawLine(x - s * 0.18f, y + s * 0.65f, x + s * 0.18f, y + s * 0.65f, iconPaint);
                break;
            case "bag":
                r.set(x - s * 0.72f, y - s * 0.45f, x + s * 0.72f, y + s * 0.9f);
                c.drawRoundRect(r, s * 0.2f, s * 0.2f, iconPaint);
                r.set(x - s * 0.36f, y - s * 0.9f, x + s * 0.36f, y - s * 0.2f);
                c.drawArc(r, 180f, 180f, false, iconPaint);
                c.drawLine(x - s * 0.2f, y + s * 0.2f, x + s * 0.2f, y + s * 0.2f, iconPaint);
                break;
            case "car":
                Path car = new Path();
                car.moveTo(x - s * 0.85f, y + s * 0.3f);
                car.lineTo(x - s * 0.65f, y - s * 0.45f);
                car.lineTo(x + s * 0.65f, y - s * 0.45f);
                car.lineTo(x + s * 0.85f, y + s * 0.3f);
                car.lineTo(x + s * 0.85f, y + s * 0.68f);
                car.lineTo(x - s * 0.85f, y + s * 0.68f);
                car.close();
                c.drawPath(car, iconPaint);
                c.drawCircle(x - s * 0.45f, y + s * 0.3f, s * 0.12f, iconPaint);
                c.drawCircle(x + s * 0.45f, y + s * 0.3f, s * 0.12f, iconPaint);
                break;
            case "shirt":
                Path p = new Path();
                p.moveTo(x - s * 0.35f, y - s * 0.82f);
                p.lineTo(x - s * 0.95f, y - s * 0.42f);
                p.lineTo(x - s * 0.65f, y - s * 0.02f);
                p.lineTo(x - s * 0.48f, y - s * 0.15f);
                p.lineTo(x - s * 0.48f, y + s * 0.85f);
                p.lineTo(x + s * 0.48f, y + s * 0.85f);
                p.lineTo(x + s * 0.48f, y - s * 0.15f);
                p.lineTo(x + s * 0.65f, y - s * 0.02f);
                p.lineTo(x + s * 0.95f, y - s * 0.42f);
                p.lineTo(x + s * 0.35f, y - s * 0.82f);
                p.close();
                c.drawPath(p, iconPaint);
                break;
            case "id":
                r.set(x - s * 0.9f, y - s * 0.6f, x + s * 0.9f, y + s * 0.6f);
                c.drawRoundRect(r, s * 0.15f, s * 0.15f, iconPaint);
                c.drawCircle(x - s * 0.42f, y - s * 0.05f, s * 0.18f, iconPaint);
                c.drawLine(x + s * 0.05f, y - s * 0.2f, x + s * 0.62f, y - s * 0.2f, iconPaint);
                c.drawLine(x + s * 0.05f, y + s * 0.18f, x + s * 0.52f, y + s * 0.18f, iconPaint);
                break;
            case "folder":
                Path f = new Path();
                f.moveTo(x - s * 0.9f, y - s * 0.65f);
                f.lineTo(x - s * 0.22f, y - s * 0.65f);
                f.lineTo(x, y - s * 0.42f);
                f.lineTo(x + s * 0.9f, y - s * 0.42f);
                f.lineTo(x + s * 0.9f, y + s * 0.65f);
                f.lineTo(x - s * 0.9f, y + s * 0.65f);
                f.close();
                c.drawPath(f, iconPaint);
                break;
            case "invoice":
                r.set(x - s * 0.62f, y - s * 0.85f, x + s * 0.62f, y + s * 0.85f);
                c.drawRoundRect(r, s * 0.12f, s * 0.12f, iconPaint);
                c.drawLine(x - s * 0.34f, y - s * 0.38f, x + s * 0.34f, y - s * 0.38f, iconPaint);
                c.drawLine(x - s * 0.34f, y, x + s * 0.34f, y, iconPaint);
                c.drawLine(x - s * 0.34f, y + s * 0.38f, x + s * 0.14f, y + s * 0.38f, iconPaint);
                break;
            case "heart_card":
                c.drawCircle(x, y, s * 0.72f, iconPaint);
                c.drawLine(x, y - s * 0.3f, x, y + s * 0.3f, iconPaint);
                c.drawLine(x - s * 0.3f, y, x + s * 0.3f, y, iconPaint);
                break;
            case "doc":
                r.set(x - s * 0.6f, y - s * 0.8f, x + s * 0.6f, y + s * 0.8f);
                c.drawRoundRect(r, s * 0.14f, s * 0.14f, iconPaint);
                c.drawLine(x, y - s * 0.32f, x, y + s * 0.32f, iconPaint);
                c.drawLine(x - s * 0.32f, y, x + s * 0.32f, y, iconPaint);
                break;
            case "light":
                c.drawCircle(x, y - s * 0.08f, s * 0.45f, iconPaint);
                c.drawLine(x - s * 0.2f, y + s * 0.6f, x + s * 0.2f, y + s * 0.6f, iconPaint);
                c.drawLine(x, y - s * 0.92f, x, y - s * 0.72f, iconPaint);
                c.drawLine(x - s * 0.78f, y - s * 0.08f, x - s * 0.6f, y - s * 0.08f, iconPaint);
                c.drawLine(x + s * 0.6f, y - s * 0.08f, x + s * 0.78f, y - s * 0.08f, iconPaint);
                break;
            case "lock":
                r.set(x - s * 0.62f, y - s * 0.15f, x + s * 0.62f, y + s * 0.8f);
                c.drawRoundRect(r, s * 0.16f, s * 0.16f, iconPaint);
                r.set(x - s * 0.38f, y - s * 0.85f, x + s * 0.38f, y - s * 0.05f);
                c.drawArc(r, 180f, 180f, false, iconPaint);
                c.drawCircle(x, y + s * 0.3f, s * 0.1f, iconPaint);
                break;
            case "hood":
                Path hood = new Path();
                hood.moveTo(x - s * 0.82f, y + s * 0.45f);
                hood.lineTo(x + s * 0.82f, y + s * 0.45f);
                hood.lineTo(x + s * 0.55f, y - s * 0.38f);
                hood.lineTo(x - s * 0.48f, y - s * 0.15f);
                hood.close();
                c.drawPath(hood, iconPaint);
                break;
            case "back":
                c.drawLine(x + s * 0.6f, y, x - s * 0.6f, y, iconPaint);
                c.drawLine(x - s * 0.15f, y - s * 0.45f, x - s * 0.6f, y, iconPaint);
                c.drawLine(x - s * 0.15f, y + s * 0.45f, x - s * 0.6f, y, iconPaint);
                break;
            case "next":
                c.drawLine(x - s * 0.25f, y - s * 0.48f, x + s * 0.28f, y, iconPaint);
                c.drawLine(x + s * 0.28f, y, x - s * 0.25f, y + s * 0.48f, iconPaint);
                break;
            default:
                r.set(x - s * 0.72f, y - s * 0.5f, x + s * 0.72f, y + s * 0.72f);
                c.drawRoundRect(r, s * 0.15f, s * 0.15f, iconPaint);
                c.drawLine(x - s * 0.25f, y - s * 0.5f, x - s * 0.25f, y - s * 0.76f, iconPaint);
                c.drawLine(x + s * 0.25f, y - s * 0.5f, x + s * 0.25f, y - s * 0.76f, iconPaint);
                c.drawLine(x - s * 0.25f, y - s * 0.76f, x + s * 0.25f, y - s * 0.76f, iconPaint);
                break;
        }
    }

    private int hitTestIndex(float x, float y) {
        if (items.isEmpty()) return -1;
        float dx = x - cx;
        float dy = y - cy;
        float dist = (float) Math.hypot(dx, dy);
        if (dist <= closeR * 1.15f) return -2; // close
        if (dist < innerR * 0.85f || dist > outerR * 1.18f) return -3; // outside

        double angle = Math.toDegrees(Math.atan2(dy, dx));
        // Shift so index 0 is centered at -90 deg (top)
        float sweep = 360f / items.size();
        double shifted = (angle + 90.0 + sweep * 0.5) % 360.0;
        if (shifted < 0) shifted += 360.0;
        return Math.min(items.size() - 1, (int) (shifted / sweep));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int hit = hitTestIndex(event.getX(), event.getY());
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                if (hit >= 0 && hit != activeIndex) {
                    activeIndex = hit;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (hit == -2 || hit == -3) {
                    if (listener != null) listener.onCloseRequested();
                } else if (hit >= 0 && hit < items.size()) {
                    activeIndex = hit;
                    invalidate();
                    if (listener != null) listener.onItemSelected(items.get(hit));
                }
                return true;
            default:
                return true;
        }
    }
}
