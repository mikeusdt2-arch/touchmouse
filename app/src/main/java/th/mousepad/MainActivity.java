package th.mousepad;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private SharedPreferences sp;
    private float density;
    private TextView status;

    private int dp(float v) {
        return Math.round(v * density);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = Prefs.get(this);
        density = getResources().getDisplayMetrics().density;

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(36), dp(16), dp(24));
        sv.addView(root);
        setContentView(sv);

        TextView title = new TextView(this);
        title.setText("เมาส์ลอย");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(15);
        status.setPadding(0, dp(8), 0, dp(8));
        root.addView(status);

        Button openAcc = new Button(this);
        openAcc.setText("เปิดหน้าตั้งค่าการเข้าถึง");
        openAcc.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(openAcc);

        TextView help = new TextView(this);
        help.setTextSize(13);
        help.setPadding(0, dp(8), 0, dp(8));
        help.setText("วิธีเปิดใช้งาน\n"
                + "1) กดปุ่มด้านบน หา \"เมาส์ลอย\" ในรายการแอพที่ติดตั้ง แล้วเปิดสวิตช์\n"
                + "2) ถ้าสวิตช์เป็นสีเทากดไม่ได้ ให้เข้า ข้อมูลแอพ → จุดสามจุดมุมขวาบน → "
                + "อนุญาตการตั้งค่าที่จำกัด แล้วกลับไปเปิดใหม่\n"
                + "3) กันระบบฆ่าแอพ: ตั้งแบตเตอรี่ของแอพเป็น \"ไม่จำกัด\" และล็อกแอพไว้ในหน้า Recent");
        root.addView(help);

        Button appInfo = new Button(this);
        appInfo.setText("เปิดหน้าข้อมูลแอพ (แบตเตอรี่ / การตั้งค่าที่จำกัด)");
        appInfo.setOnClickListener(v -> {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        });
        root.addView(appInfo);

        addSwitch(root, "แสดงทัชแพด", Prefs.SHOW, true);
        addSwitch(root, "แตะบนแผ่นเพื่อคลิก", Prefs.TAP_CLICK, true);

        addSeek(root, "ความไว", Prefs.SENS, 0, 100, Prefs.DEF_SENS, "");
        addSeek(root, "ความทึบของแผ่น (น้อย = โปร่ง)", Prefs.PAD_ALPHA, 20, 100,
                Prefs.DEF_PAD_ALPHA, "%");
        addSeek(root, "ความทึบของเคอร์เซอร์", Prefs.CURSOR_ALPHA, 30, 100,
                Prefs.DEF_CURSOR_ALPHA, "%");
        addSeek(root, "ขนาดเคอร์เซอร์", Prefs.CURSOR_SIZE, 16, 80,
                Prefs.DEF_CURSOR_SIZE, " dp");

        Button reset = new Button(this);
        reset.setText("รีเซ็ตตำแหน่งและขนาดแผ่น");
        reset.setOnClickListener(v -> {
            sp.edit().putInt(Prefs.RESET, sp.getInt(Prefs.RESET, 0) + 1).apply();
            Toast.makeText(this, "รีเซ็ตแล้ว", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(16);
        root.addView(reset, rlp);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean on = isServiceEnabled();
        status.setText(on ? "สถานะ: เปิดใช้งานอยู่ ✓" : "สถานะ: ยังไม่ได้เปิดสิทธิ์การเข้าถึง");
        status.setTextColor(on ? 0xFF1B7F3B : 0xFFC62828);
    }

    private boolean isServiceEnabled() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        ComponentName me = new ComponentName(this, MouseService.class);
        return enabled.contains(me.flattenToString())
                || enabled.contains(me.flattenToShortString());
    }

    private void addSwitch(LinearLayout root, String text, final String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(text);
        s.setTextSize(16);
        s.setChecked(sp.getBoolean(key, def));
        s.setPadding(0, dp(12), 0, dp(12));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean checked) {
                sp.edit().putBoolean(key, checked).apply();
            }
        });
        root.addView(s);
    }

    private void addSeek(LinearLayout root, final String title, final String key,
                         final int min, int max, int def, final String unit) {
        final TextView label = new TextView(this);
        label.setTextSize(15);
        label.setPadding(0, dp(12), 0, 0);
        root.addView(label);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        int cur = sp.getInt(key, def);
        sb.setProgress(cur - min);
        label.setText(title + ": " + cur + unit);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                int val = min + progress;
                label.setText(title + ": " + val + unit);
                if (fromUser) sp.edit().putInt(key, val).apply();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        root.addView(sb);
    }
}
