package th.mousepad;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String FILE = "touchmouse";

    static final String SENS = "sens";               // 0..100
    static final String PAD_ALPHA = "padAlpha";      // 20..100 (%)
    static final String CURSOR_ALPHA = "cursorAlpha";// 30..100 (%)
    static final String CURSOR_SIZE = "cursorSize";  // dp
    static final String TAP_CLICK = "tapClick";
    static final String SHOW = "show";
    static final String COLLAPSED = "collapsed";
    static final String PAD_X = "padX";
    static final String PAD_Y = "padY";
    static final String PAD_W = "padW";              // px
    static final String PAD_H = "padH";              // px
    static final String BUBBLE_X = "bubbleX";
    static final String BUBBLE_Y = "bubbleY";
    static final String RESET = "resetTick";

    static final int DEF_SENS = 25;
    static final int DEF_PAD_ALPHA = 80;
    static final int DEF_CURSOR_ALPHA = 100;
    static final int DEF_CURSOR_SIZE = 32;

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** Slider 0..100 -> pointer speed multiplier 0.3x .. 5.0x */
    static float speedFactor(int progress) {
        return 0.3f + (progress / 100f) * 4.7f;
    }
}
