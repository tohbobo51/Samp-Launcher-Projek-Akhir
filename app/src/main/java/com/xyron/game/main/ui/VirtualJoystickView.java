package com.xyron.game.main.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

public class VirtualJoystickView extends View {

    public interface OnMoveListener {
        void onMove(int leftRight, int upDown);
    }

    private static final int MAX_AXIS = 127;
    private static final float DEADZONE_RATIO = 0.08f;

    private final Paint baseFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint baseStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint guideRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickIdlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();

    private OnMoveListener listener;
    private float density;
    private float centerX;
    private float centerY;
    private float baseRadius;
    private float knobRadius;
    private float maxTravel;

    private float knobOffsetX;
    private float knobOffsetY;
    private boolean isDragging;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private int lastLR;
    private int lastUD;

    public VirtualJoystickView(Context context) {
        super(context);
        init(context);
    }

    public VirtualJoystickView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public VirtualJoystickView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        setClickable(true);
        setFocusable(false);

        baseFillPaint.setStyle(Paint.Style.FILL);
        baseFillPaint.setColor(0x5A0A0F18);

        baseStrokePaint.setStyle(Paint.Style.STROKE);
        baseStrokePaint.setStrokeWidth(1.5f * density);
        baseStrokePaint.setColor(0x4DFFFFFF);

        guideRingPaint.setStyle(Paint.Style.STROKE);
        guideRingPaint.setStrokeWidth(1.0f * density);
        guideRingPaint.setColor(0x22FFFFFF);

        activeRingPaint.setStyle(Paint.Style.STROKE);
        activeRingPaint.setStrokeWidth(2.2f * density);
        activeRingPaint.setColor(0xB838BDF8);

        tickIdlePaint.setStyle(Paint.Style.FILL);
        tickIdlePaint.setColor(0x59FFFFFF);

        tickActivePaint.setStyle(Paint.Style.FILL);
        tickActivePaint.setColor(0xE638BDF8);

        knobGlowPaint.setStyle(Paint.Style.FILL);
        knobGlowPaint.setColor(0x3838BDF8);

        knobFillPaint.setStyle(Paint.Style.FILL);
        knobFillPaint.setColor(0xD9161F2D);

        knobStrokePaint.setStyle(Paint.Style.STROKE);
        knobStrokePaint.setStrokeWidth(1.8f * density);
        knobStrokePaint.setColor(0x99FFFFFF);

        knobDotPaint.setStyle(Paint.Style.FILL);
        knobDotPaint.setColor(0xB3FFFFFF);
    }

    public void setOnMoveListener(OnMoveListener listener) {
        this.listener = listener;
    }

    public void reset() {
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        isDragging = false;
        knobOffsetX = 0f;
        knobOffsetY = 0f;
        dispatchAxis(0, 0);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        centerX = w * 0.5f;
        centerY = h * 0.5f;
        float minDim = Math.min(w, h);
        baseRadius = minDim * 0.43f;
        knobRadius = minDim * 0.19f;
        maxTravel = Math.max(1f, baseRadius - knobRadius * 0.58f);
        baseFillPaint.setShader(new RadialGradient(
                centerX, centerY, baseRadius,
                new int[]{0x42141E2E, 0x6E080D15},
                new float[]{0.35f, 1.0f},
                Shader.TileMode.CLAMP
        ));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (baseRadius <= 0f) {
            return;
        }

        // Smooth visual spring-back after finger release
        if (!isDragging && (Math.abs(knobOffsetX) > 0.4f || Math.abs(knobOffsetY) > 0.4f)) {
            knobOffsetX *= 0.55f;
            knobOffsetY *= 0.55f;
            postInvalidateOnAnimation();
        } else if (!isDragging) {
            knobOffsetX = 0f;
            knobOffsetY = 0f;
        }

        // Outer translucent glass pad
        canvas.drawCircle(centerX, centerY, baseRadius, baseFillPaint);
        canvas.drawCircle(centerX, centerY, baseRadius * 0.58f, guideRingPaint);

        if (isDragging) {
            canvas.drawCircle(centerX, centerY, baseRadius, activeRingPaint);
        } else {
            canvas.drawCircle(centerX, centerY, baseRadius, baseStrokePaint);
        }

        // Subtle directional chevrons
        float normX = (maxTravel > 0f) ? (knobOffsetX / maxTravel) : 0f;
        float normY = (maxTravel > 0f) ? (knobOffsetY / maxTravel) : 0f;
        float tickDist = baseRadius * 0.79f;
        float tickSize = 4.2f * density;
        drawTick(canvas, centerX, centerY - tickDist, 0f, tickSize, normY < -0.25f);
        drawTick(canvas, centerX, centerY + tickDist, 180f, tickSize, normY > 0.25f);
        drawTick(canvas, centerX - tickDist, centerY, -90f, tickSize, normX < -0.25f);
        drawTick(canvas, centerX + tickDist, centerY, 90f, tickSize, normX > 0.25f);

        // Floating thumb knob
        float kx = centerX + knobOffsetX;
        float ky = centerY + knobOffsetY;

        if (isDragging) {
            canvas.drawCircle(kx, ky, knobRadius + 4.5f * density, knobGlowPaint);
            knobStrokePaint.setColor(0xE638BDF8);
            knobDotPaint.setColor(0xFF7DD3FC);
        } else {
            knobStrokePaint.setColor(0x88FFFFFF);
            knobDotPaint.setColor(0x99FFFFFF);
        }

        knobFillPaint.setShader(new RadialGradient(
                kx - knobRadius * 0.25f, ky - knobRadius * 0.25f, knobRadius * 1.3f,
                new int[]{0xE6283548, 0xE60F1722},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(kx, ky, knobRadius, knobFillPaint);
        canvas.drawCircle(kx, ky, knobRadius, knobStrokePaint);
        canvas.drawCircle(kx, ky, knobRadius * 0.24f, knobDotPaint);
    }

    private void drawTick(Canvas canvas, float cx, float cy, float degrees, float size, boolean active) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(degrees);
        arrowPath.reset();
        arrowPath.moveTo(0f, -size);
        arrowPath.lineTo(size * 0.9f, size * 0.55f);
        arrowPath.lineTo(-size * 0.9f, size * 0.55f);
        arrowPath.close();
        canvas.drawPath(arrowPath, active ? tickActivePaint : tickIdlePaint);
        canvas.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                activePointerId = event.getPointerId(0);
                isDragging = true;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                updateFromPoint(event.getX(0), event.getY(0));
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (activePointerId == MotionEvent.INVALID_POINTER_ID) {
                    int idx = event.getActionIndex();
                    activePointerId = event.getPointerId(idx);
                    isDragging = true;
                    updateFromPoint(event.getX(idx), event.getY(idx));
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                int idx = event.findPointerIndex(activePointerId);
                if (idx >= 0) {
                    updateFromPoint(event.getX(idx), event.getY(idx));
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                int idx = event.getActionIndex();
                if (event.getPointerId(idx) == activePointerId) {
                    releaseStick();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                releaseStick();
                return true;
            }
            default:
                return super.onTouchEvent(event);
        }
    }

    private void updateFromPoint(float x, float y) {
        float dx = x - centerX;
        float dy = y - centerY;
        float dist = (float) Math.hypot(dx, dy);

        if (dist > maxTravel && dist > 0f) {
            float scale = maxTravel / dist;
            dx *= scale;
            dy *= scale;
            dist = maxTravel;
        }

        knobOffsetX = dx;
        knobOffsetY = dy;

        float magRatio = (maxTravel > 0f) ? (dist / maxTravel) : 0f;
        if (magRatio < DEADZONE_RATIO || dist <= 0f) {
            dispatchAxis(0, 0);
        } else {
            // Rescale past deadzone smoothly to full 0..1 range
            float remapped = Math.min(1f, (magRatio - DEADZONE_RATIO) / (1f - DEADZONE_RATIO));
            // Push slightly toward crisp jog/walk feel while keeping full analog control
            float nx = (dx / dist) * remapped;
            float ny = (dy / dist) * remapped;
            int lr = clampAxis(Math.round(nx * MAX_AXIS));
            int ud = clampAxis(Math.round(ny * MAX_AXIS));
            dispatchAxis(lr, ud);
        }

        invalidate();
    }

    private void releaseStick() {
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        isDragging = false;
        dispatchAxis(0, 0);
        postInvalidateOnAnimation();
    }

    private void dispatchAxis(int lr, int ud) {
        if (lr != lastLR || ud != lastUD) {
            lastLR = lr;
            lastUD = ud;
            if (listener != null) {
                listener.onMove(lr, ud);
            }
        }
    }

    private static int clampAxis(int value) {
        if (value < -MAX_AXIS) return -MAX_AXIS;
        if (value > MAX_AXIS) return MAX_AXIS;
        return value;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        reset();
    }
}
