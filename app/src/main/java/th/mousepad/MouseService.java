package th.mousepad;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MouseService extends AccessibilityService
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private WindowManager wm;
    private SharedPreferences sp;
    private float density;
    private int screenW, screenH;
    private boolean built;

    // cursor
    private CursorView cursor;
    private WindowManager.LayoutParams cursorLp;
    private boolean cursorOn;
    private float cx, cy;

    // pad
    private LinearLayout pad;
    private WindowManager.LayoutParams padLp;
    private boolean padOn;
    private TextView btnDrag, btnSwitch, btnClose;
    private View touchPage;
    private LinearLayout menuPage;
    private boolean menuShown;
    private boolean closeArmed;

    // collapsed bubble
    private TextView bubble;
    private WindowManager.LayoutParams bubbleLp;
    private boolean bubbleOn;

    // press-and-hold drag
    private boolean dragLock;
    private boolean dragActive, dragInFlight, dragEnding;
    private GestureDescription.StrokeDescription dragStroke;
    private float dragLastX, dragLastY, dragTargetX, dragTargetY;

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        if (built) teardown();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        sp = Prefs.get(this);
        density = getResources().getDisplayMetrics().density;
        readScreen();
        cx = screenW / 2f;
        cy = screenH / 2f;
        dragLock = false;
        menuShown = false;
        closeArmed = false;
        buildCursor();
        buildPad();
        buildBubble();
        built = true;
        sp.registerOnSharedPreferenceChangeListener(this);
        applyAppearance();
        applyVisibility();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        teardown();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        teardown();
        super.onDestroy();
    }

    private void teardown() {
        if (!built) return;
        built = false;
        try {
            sp.unregisterOnSharedPreferenceChangeListener(this);
        } catch (Exception ignored) {
        }
        dragLock = false;
        endDrag();
        setPad(false);
        setBubble(false);
        setCursor(false);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!built) return;
        readScreen();
        cx = clamp(cx, 0, screenW - 1);
        cy = clamp(cy, 0, screenH - 1);
        updateCursorPos();
        clampPad();
        clampBubble();
        if (padOn) wm.updateViewLayout(pad, padLp);
        if (bubbleOn) wm.updateViewLayout(bubble, bubbleLp);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (!built) return;
        if (Prefs.RESET.equals(key)) {
            resetLayout();
        }
        applyAppearance();
        applyVisibility();
    }

    // ------------------------------------------------------------------ helpers

    private int dp(float v) {
        return Math.round(v * density);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static int clampI(int v, int lo, int hi) {
        if (hi < lo) hi = lo;
        return Math.max(lo, Math.min(hi, v));
    }

    @SuppressWarnings("deprecation")
    private void readScreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            Rect b = wm.getMaximumWindowMetrics().getBounds();
            screenW = b.width();
            screenH = b.height();
        } else {
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            screenW = dm.widthPixels;
            screenH = dm.heightPixels;
        }
    }

    private WindowManager.LayoutParams overlayParams(int w, int h, boolean touchable) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        flags |= touchable
                ? WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                : WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return lp;
    }

    private void tint(View v, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(8));
        v.setBackground(g);
    }

    private TextView label(String text, float sizeSp) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(sizeSp);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        tint(t, 0xFF34343F);
        return t;
    }

    // ------------------------------------------------------------------ cursor

    private void buildCursor() {
        cursor = new CursorView(this);
        int s = dp(sp.getInt(Prefs.CURSOR_SIZE, Prefs.DEF_CURSOR_SIZE));
        cursorLp = overlayParams(s, s, false);
        syncCursorLp();
    }

    private void syncCursorLp() {
        cursorLp.x = Math.round(cx - CursorView.HOT);
        cursorLp.y = Math.round(cy - CursorView.HOT);
    }

    private void updateCursorPos() {
        syncCursorLp();
        if (cursorOn) wm.updateViewLayout(cursor, cursorLp);
    }

    private void setCursor(boolean want) {
        if (want && !cursorOn) {
            syncCursorLp();
            try {
                wm.addView(cursor, cursorLp);
                cursorOn = true;
            } catch (Exception ignored) {
            }
        } else if (!want && cursorOn) {
            try {
                wm.removeView(cursor);
            } catch (Exception ignored) {
            }
            cursorOn = false;
        }
    }

    private void moveCursor(float dx, float dy) {
        float f = Prefs.speedFactor(sp.getInt(Prefs.SENS, Prefs.DEF_SENS));
        cx = clamp(cx + dx * f, 0, screenW - 1);
        cy = clamp(cy + dy * f, 0, screenH - 1);
        updateCursorPos();
        if (dragActive && !dragEnding) {
            dragTargetX = cx;
            dragTargetY = cy;
            pumpDrag();
        }
    }

    // ------------------------------------------------------------------ gestures

    private void tapAt(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.StrokeDescription s =
                new GestureDescription.StrokeDescription(p, 0, 60);
        dispatchGesture(new GestureDescription.Builder().addStroke(s).build(), null, null);
        cursor.flash();
    }

    private void toggleDrag() {
        if (dragLock) {
            dragLock = false;
            endDrag();
        } else {
            dragLock = true;
            startDrag();
        }
        refreshButtons();
    }

    private void cancelDragLock() {
        if (dragLock) {
            dragLock = false;
            endDrag();
            refreshButtons();
        }
    }

    private void startDrag() {
        dragActive = true;
        dragEnding = false;
        dragInFlight = false;
        dragStroke = null;
        dragLastX = cx;
        dragLastY = cy;
        dragTargetX = cx;
        dragTargetY = cy;
        pumpDrag();
    }

    private void endDrag() {
        if (!dragActive) return;
        dragEnding = true;
        dragTargetX = cx;
        dragTargetY = cy;
        pumpDrag();
    }

    private void resetDragState() {
        dragActive = false;
        dragInFlight = false;
        dragEnding = false;
        dragStroke = null;
    }

    /** Sends the next piece of the held stroke, one at a time. */
    private void pumpDrag() {
        if (!dragActive || dragInFlight) return;
        boolean moving = dragTargetX != dragLastX || dragTargetY != dragLastY;
        if (dragStroke != null && !moving && !dragEnding) return; // holding still

        Path p = new Path();
        p.moveTo(dragLastX, dragLastY);
        if (moving) p.lineTo(dragTargetX, dragTargetY);
        boolean willContinue = !dragEnding;
        long dur = moving ? 30 : 10;

        GestureDescription.StrokeDescription s;
        if (dragStroke == null) {
            s = new GestureDescription.StrokeDescription(p, 0, dur, willContinue);
        } else {
            s = dragStroke.continueStroke(p, 0, dur, willContinue);
        }
        dragStroke = s;
        dragLastX = dragTargetX;
        dragLastY = dragTargetY;
        dragInFlight = true;

        boolean ok = dispatchGesture(
                new GestureDescription.Builder().addStroke(s).build(),
                new GestureResultCallback() {
                    @Override
                    public void onCompleted(GestureDescription g) {
                        dragInFlight = false;
                        if (dragEnding) {
                            resetDragState();
                        } else {
                            pumpDrag();
                        }
                    }

                    @Override
                    public void onCancelled(GestureDescription g) {
                        resetDragState();
                        dragLock = false;
                        refreshButtons();
                    }
                }, null);
        if (!ok) {
            resetDragState();
            dragLock = false;
            refreshButtons();
        }
    }

    // ------------------------------------------------------------------ pad

    // Smallest window: touch area 100 x 80 dp plus the bars around it.
    private int minPadW() {
        return dp(106);
    }

    private int minPadH() {
        return dp(144);
    }

    private void defaultPadGeometry(WindowManager.LayoutParams lp) {
        lp.width = Math.min(dp(240), screenW - dp(16));
        lp.height = Math.min(dp(200), screenH - dp(16));
        lp.x = screenW - lp.width - dp(12);
        lp.y = screenH - lp.height - dp(48);
    }

    private void clampPad() {
        padLp.width = clampI(padLp.width, minPadW(), screenW);
        padLp.height = clampI(padLp.height, minPadH(), screenH);
        padLp.x = clampI(padLp.x, 0, screenW - padLp.width);
        padLp.y = clampI(padLp.y, 0, screenH - padLp.height);
    }

    private void savePad() {
        sp.edit()
                .putInt(Prefs.PAD_X, padLp.x)
                .putInt(Prefs.PAD_Y, padLp.y)
                .putInt(Prefs.PAD_W, padLp.width)
                .putInt(Prefs.PAD_H, padLp.height)
                .apply();
    }

    private LinearLayout.LayoutParams menuRow() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.topMargin = dp(2);
        lp.bottomMargin = dp(2);
        return lp;
    }

    private void buildPad() {
        padLp = overlayParams(dp(240), dp(200), true);
        if (sp.contains(Prefs.PAD_W) && sp.contains(Prefs.PAD_H)) {
            padLp.width = sp.getInt(Prefs.PAD_W, dp(240));
            padLp.height = sp.getInt(Prefs.PAD_H, dp(200));
            padLp.x = sp.getInt(Prefs.PAD_X, 0);
            padLp.y = sp.getInt(Prefs.PAD_Y, 0);
        } else {
            defaultPadGeometry(padLp);
        }
        clampPad();

        pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF17171C);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), 0xFF55555F);
        pad.setBackground(bg);
        pad.setPadding(dp(3), dp(3), dp(3), dp(3));

        // top bar: move handle, collapse, page switch
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView handle = label("ย้าย", 12);
        TextView bCollapse = label("—", 14);
        btnSwitch = label("⇄", 14);
        top.addView(handle, new LinearLayout.LayoutParams(0, dp(28), 1f));
        LinearLayout.LayoutParams lpCol = new LinearLayout.LayoutParams(dp(28), dp(28));
        lpCol.leftMargin = dp(3);
        top.addView(bCollapse, lpCol);
        LinearLayout.LayoutParams lpSw = new LinearLayout.LayoutParams(dp(28), dp(28));
        lpSw.leftMargin = dp(3);
        top.addView(btnSwitch, lpSw);
        pad.addView(top, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // body: touch page and menu page share the same space
        FrameLayout body = new FrameLayout(this);
        LinearLayout.LayoutParams lpBody = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        lpBody.topMargin = dp(2);
        lpBody.bottomMargin = dp(2);
        pad.addView(body, lpBody);

        touchPage = new TouchArea(this);
        body.addView(touchPage, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        menuPage = new LinearLayout(this);
        menuPage.setOrientation(LinearLayout.VERTICAL);
        menuPage.setVisibility(View.GONE);
        GradientDrawable mbg = new GradientDrawable();
        mbg.setColor(0xFF2B2B33);
        mbg.setCornerRadius(dp(10));
        menuPage.setBackground(mbg);
        menuPage.setPadding(dp(3), dp(1), dp(3), dp(1));
        btnDrag = label("ลาก", 12);
        TextView bSettings = label("⚙ ตั้งค่า", 12);
        btnClose = label("✕ ปิดแอพ", 12);
        menuPage.addView(btnDrag, menuRow());
        menuPage.addView(bSettings, menuRow());
        menuPage.addView(btnClose, menuRow());
        body.addView(menuPage, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // bottom strip: resize grip sits outside the touch area
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        View spacer = new View(this);
        bottom.addView(spacer, new LinearLayout.LayoutParams(0, dp(26), 1f));
        TextView grip = label("◢", 14);
        bottom.addView(grip, new LinearLayout.LayoutParams(dp(40), dp(26)));
        pad.addView(bottom, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // move
        handle.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy;
            int ox, oy;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX();
                        sy = e.getRawY();
                        ox = padLp.x;
                        oy = padLp.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        padLp.x = clampI(ox + Math.round(e.getRawX() - sx), 0, screenW - padLp.width);
                        padLp.y = clampI(oy + Math.round(e.getRawY() - sy), 0, screenH - padLp.height);
                        if (padOn) wm.updateViewLayout(pad, padLp);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        savePad();
                        return true;
                }
                return false;
            }
        });

        // resize (width and height are independent, from the minimum up to full screen)
        grip.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy;
            int ow, oh;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX();
                        sy = e.getRawY();
                        ow = padLp.width;
                        oh = padLp.height;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        padLp.width = clampI(ow + Math.round(e.getRawX() - sx),
                                minPadW(), screenW - padLp.x);
                        padLp.height = clampI(oh + Math.round(e.getRawY() - sy),
                                minPadH(), screenH - padLp.y);
                        if (padOn) wm.updateViewLayout(pad, padLp);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        savePad();
                        return true;
                }
                return false;
            }
        });

        btnSwitch.setOnClickListener(v -> setMenuShown(!menuShown));
        bCollapse.setOnClickListener(v -> setCollapsed(true));
        btnDrag.setOnClickListener(v -> toggleDrag());
        bSettings.setOnClickListener(v -> {
            try {
                Intent i = new Intent(this, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception ignored) {
            }
        });
        btnClose.setOnClickListener(v -> {
            if (!closeArmed) {
                // first tap asks for confirmation; a second tap within 3 s turns the service off
                closeArmed = true;
                btnClose.setText("แตะซ้ำเพื่อปิด");
                tint(btnClose, 0xFFC62828);
                btnClose.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        closeArmed = false;
                        btnClose.setText("✕ ปิดแอพ");
                        tint(btnClose, 0xFF34343F);
                    }
                }, 3000);
            } else {
                closeArmed = false;
                disableSelf();
            }
        });
    }

    private void setMenuShown(boolean show) {
        menuShown = show;
        touchPage.setVisibility(show ? View.GONE : View.VISIBLE);
        menuPage.setVisibility(show ? View.VISIBLE : View.GONE);
        refreshButtons();
    }

    private void refreshButtons() {
        if (btnDrag == null) return;
        btnDrag.setText(dragLock ? "ปล่อย" : "ลาก");
        tint(btnDrag, dragLock ? 0xFF2E9E4F : 0xFF34343F);
        // switch turns green while a drag is being held, so it is visible on the touch page
        tint(btnSwitch, dragLock ? 0xFF2E9E4F : 0xFF34343F);
        cursor.setHolding(dragLock);
    }

    private void setPad(boolean want) {
        if (want && !padOn) {
            try {
                wm.addView(pad, padLp);
                padOn = true;
            } catch (Exception ignored) {
            }
        } else if (!want && padOn) {
            try {
                wm.removeView(pad);
            } catch (Exception ignored) {
            }
            padOn = false;
        }
    }

    private void setCollapsed(boolean c) {
        sp.edit().putBoolean(Prefs.COLLAPSED, c).apply();
        applyVisibility();
    }

    // the pad's touch surface
    private final class TouchArea extends View {
        private final int slop;
        private final Paint hint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downX, downY, lastX, lastY;
        private long downTime;
        private boolean moving;

        TouchArea(Context c) {
            super(c);
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
            hint.setColor(0x66FFFFFF);
            hint.setTextAlign(Paint.Align.CENTER);
            hint.setTextSize(dp(12));
            GradientDrawable g = new GradientDrawable();
            g.setColor(0xFF2B2B33);
            g.setCornerRadius(dp(10));
            setBackground(g);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (getWidth() > dp(200)) {
                canvas.drawText("ลากนิ้วเพื่อเลื่อน · แตะเพื่อคลิก",
                        getWidth() / 2f, getHeight() / 2f, hint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = lastX = e.getX();
                    downY = lastY = e.getY();
                    downTime = e.getEventTime();
                    moving = false;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float x = e.getX(), y = e.getY();
                    if (!moving) {
                        // dead zone so a tap doesn't nudge the cursor off target
                        if (Math.hypot(x - downX, y - downY) < slop) return true;
                        moving = true;
                        lastX = x;
                        lastY = y;
                        return true;
                    }
                    moveCursor(x - lastX, y - lastY);
                    lastX = x;
                    lastY = y;
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    if (!moving && !dragActive
                            && sp.getBoolean(Prefs.TAP_CLICK, true)
                            && e.getEventTime() - downTime < 300) {
                        tapAt(cx, cy);
                    }
                    return true;
                default:
                    return true;
            }
        }
    }

    // ------------------------------------------------------------------ bubble

    private void clampBubble() {
        bubbleLp.x = clampI(bubbleLp.x, 0, screenW - bubbleLp.width);
        bubbleLp.y = clampI(bubbleLp.y, 0, screenH - bubbleLp.height);
    }

    private void buildBubble() {
        bubble = new TextView(this);
        bubble.setText("");
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(12);
        bubble.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xFF2E7BD6);
        g.setStroke(dp(1), 0xFFFFFFFF);
        bubble.setBackground(g);

        int s = dp(28);
        bubbleLp = overlayParams(s, s, true);
        bubbleLp.x = sp.getInt(Prefs.BUBBLE_X, screenW - s - dp(8));
        bubbleLp.y = sp.getInt(Prefs.BUBBLE_Y, screenH / 2);
        clampBubble();

        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        bubble.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy;
            int ox, oy;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX();
                        sy = e.getRawY();
                        ox = bubbleLp.x;
                        oy = bubbleLp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                        if (!moved && Math.hypot(dx, dy) < slop) return true;
                        moved = true;
                        bubbleLp.x = clampI(ox + Math.round(dx), 0, screenW - bubbleLp.width);
                        bubbleLp.y = clampI(oy + Math.round(dy), 0, screenH - bubbleLp.height);
                        if (bubbleOn) wm.updateViewLayout(bubble, bubbleLp);
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            sp.edit()
                                    .putInt(Prefs.BUBBLE_X, bubbleLp.x)
                                    .putInt(Prefs.BUBBLE_Y, bubbleLp.y)
                                    .apply();
                        } else {
                            setCollapsed(false);
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                }
                return false;
            }
        });
    }

    private void setBubble(boolean want) {
        if (want && !bubbleOn) {
            try {
                wm.addView(bubble, bubbleLp);
                bubbleOn = true;
            } catch (Exception ignored) {
            }
        } else if (!want && bubbleOn) {
            try {
                wm.removeView(bubble);
            } catch (Exception ignored) {
            }
            bubbleOn = false;
        }
    }

    // ------------------------------------------------------------------ settings -> UI

    private void applyAppearance() {
        float padA = sp.getInt(Prefs.PAD_ALPHA, Prefs.DEF_PAD_ALPHA) / 100f;
        pad.setAlpha(padA);
        bubble.setAlpha(padA);
        cursor.setAlpha(sp.getInt(Prefs.CURSOR_ALPHA, Prefs.DEF_CURSOR_ALPHA) / 100f);
        int s = dp(sp.getInt(Prefs.CURSOR_SIZE, Prefs.DEF_CURSOR_SIZE));
        if (cursorLp.width != s) {
            cursorLp.width = s;
            cursorLp.height = s;
            if (cursorOn) wm.updateViewLayout(cursor, cursorLp);
        }
        refreshButtons();
    }

    private void applyVisibility() {
        boolean show = sp.getBoolean(Prefs.SHOW, true);
        boolean collapsed = sp.getBoolean(Prefs.COLLAPSED, false);
        boolean padVisible = show && !collapsed;
        if (!padVisible) cancelDragLock();
        setPad(padVisible);
        setCursor(padVisible);
        setBubble(show && collapsed);
    }

    private void resetLayout() {
        defaultPadGeometry(padLp);
        clampPad();
        bubbleLp.x = screenW - bubbleLp.width - dp(8);
        bubbleLp.y = screenH / 2;
        clampBubble();
        cx = screenW / 2f;
        cy = screenH / 2f;
        updateCursorPos();
        if (padOn) wm.updateViewLayout(pad, padLp);
        if (bubbleOn) wm.updateViewLayout(bubble, bubbleLp);
        sp.edit()
                .putInt(Prefs.PAD_X, padLp.x)
                .putInt(Prefs.PAD_Y, padLp.y)
                .putInt(Prefs.PAD_W, padLp.width)
                .putInt(Prefs.PAD_H, padLp.height)
                .putInt(Prefs.BUBBLE_X, bubbleLp.x)
                .putInt(Prefs.BUBBLE_Y, bubbleLp.y)
                .apply();
    }
        }
