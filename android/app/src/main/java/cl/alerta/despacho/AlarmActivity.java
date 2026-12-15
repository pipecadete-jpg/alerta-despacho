package cl.alerta.despacho;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Pantalla roja que aparece sobre la pantalla de bloqueo cuando suena la alarma. */
public class AlarmActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private boolean red = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager km = getSystemService(KeyguardManager.class);
            if (km != null) km.requestDismissKeyguard(this, null);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(48, 48, 48, 48);
        root.setBackgroundColor(Color.rgb(232, 37, 26));

        TextView title = new TextView(this);
        title.setText("¡DESPACHO!");
        title.setTextColor(Color.WHITE);
        title.setTextSize(52);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView heard = new TextView(this);
        heard.setText("«" + ListenService.lastTrigger + "»");
        heard.setTextColor(Color.WHITE);
        heard.setTextSize(22);
        heard.setGravity(Gravity.CENTER);
        heard.setPadding(0, 24, 0, 64);
        root.addView(heard);

        Button off = new Button(this);
        off.setText("APAGAR ALARMA");
        off.setTextSize(28);
        off.setTypeface(Typeface.DEFAULT_BOLD);
        off.setTextColor(Color.BLACK);
        off.setBackgroundColor(Color.WHITE);
        off.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 320));
        off.setOnClickListener(v -> {
            Intent i = new Intent(this, ListenService.class).setAction(ListenService.ACTION_DISMISS);
            startService(i);
            finish();
        });
        root.addView(off);

        setContentView(root);
        blink();
    }

    private void blink() {
        handler.postDelayed(() -> {
            if (isFinishing()) return;
            if (!"alarm".equals(ListenService.state)) {
                finish();
                return;
            }
            red = !red;
            root.setBackgroundColor(red ? Color.rgb(232, 37, 26) : Color.rgb(13, 15, 17));
            blink();
        }, 500);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
