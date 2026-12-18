package cl.alerta.despacho;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_PERMS = 1;
    private static final int RED = Color.rgb(232, 37, 26);
    private static final int GREEN = Color.rgb(11, 107, 58);
    private static final int DARK = Color.rgb(13, 15, 17);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status, heard, logView, hint;
    private LinearLayout readout;
    private Button main, test, battery, fullScreen;
    private boolean testing = false;
    private boolean startAfterPerms = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = dp(16);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad, pad, pad);

        TextView title = text("Alerta de despacho", 24, true);
        col.addView(title);

        readout = new LinearLayout(this);
        readout.setOrientation(LinearLayout.VERTICAL);
        readout.setGravity(Gravity.CENTER);
        readout.setBackgroundColor(DARK);
        readout.setPadding(pad, dp(32), pad, dp(32));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(12);
        readout.setLayoutParams(rlp);
        status = text("Desactivada", 36, true);
        status.setTextColor(Color.WHITE);
        status.setGravity(Gravity.CENTER);
        heard = text("", 16, false);
        heard.setTextColor(Color.rgb(200, 206, 211));
        heard.setGravity(Gravity.CENTER);
        readout.addView(status);
        readout.addView(heard);
        col.addView(readout);

        main = bigButton("Activar escucha", GREEN);
        main.setOnClickListener(v -> onMain());
        col.addView(main);

        col.addView(label("Frase que activa la alarma (varias separadas por coma)"));
        EditText phrases = new EditText(this);
        phrases.setText(Prefs.phrases(this));
        phrases.setTextSize(20);
        phrases.setInputType(InputType.TYPE_CLASS_TEXT);
        phrases.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) {
                Prefs.setPhrases(MainActivity.this, s.toString());
                handler.removeCallbacks(reload);
                handler.postDelayed(reload, 1500);
            }
        });
        col.addView(phrases);
        TextView note = text("«base cinco cinco», «base 55» y «base cincuenta y cinco» cuentan como lo mismo.", 13, false);
        col.addView(note);

        CheckBox radio = new CheckBox(this);
        radio.setText("Modo radio (recomendado): busca solo tu frase. Más sensible con audio de radio o por cable.");
        radio.setTextSize(16);
        radio.setChecked(Prefs.radioMode(this));
        radio.setOnCheckedChangeListener((b, c) -> {
            Prefs.setRadioMode(this, c);
            reload.run();
        });
        col.addView(radio);
        col.addView(text("Desactívalo solo para ver en pantalla todo lo que la app entiende (sirve para revisar si el audio llega bien).", 13, false));

        CheckBox auto = new CheckBox(this);
        auto.setText("Volver a escuchar sola al apagar la alarma");
        auto.setTextSize(16);
        auto.setChecked(Prefs.autoResume(this));
        auto.setOnCheckedChangeListener((b, c) -> Prefs.setAutoResume(this, c));
        col.addView(auto);

        test = bigButton("Probar alarma (3 s)", Color.DKGRAY);
        test.setOnClickListener(v -> testAlarm());
        col.addView(test);

        col.addView(label("Para que funcione con el teléfono bloqueado"));
        hint = text("", 14, false);
        col.addView(hint);
        battery = bigButton("Quitar ahorro de batería a esta app", Color.DKGRAY);
        battery.setOnClickListener(v -> openBattery());
        col.addView(battery);
        fullScreen = bigButton("Permitir alarma a pantalla completa", Color.DKGRAY);
        fullScreen.setOnClickListener(v -> openFullScreen());
        col.addView(fullScreen);

        col.addView(label("Detecciones"));
        logView = text("", 14, false);
        col.addView(logView);
        Button clear = new Button(this);
        clear.setText("Borrar historial");
        clear.setOnClickListener(v -> { Prefs.clearLog(this); refresh(); });
        col.addView(clear);

        col.addView(text("Es un apoyo: no reemplaza la radio. Con mucho ruido o sirena puede no detectar la frase.", 13, false));

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
        askPermissions(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        tick();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tickRunnable);
    }

    /** Si está escuchando, rehace el reconocedor con la frase o el modo nuevos. */
    private final Runnable reload = () -> {
        String st = ListenService.state;
        if ("listening".equals(st) || "paused".equals(st)) {
            startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_RELOAD));
        }
    };

    private final Runnable tickRunnable = this::tick;

    private void tick() {
        refresh();
        handler.removeCallbacks(tickRunnable);
        handler.postDelayed(tickRunnable, 500);
    }

    private void refresh() {
        String s = ListenService.state;
        switch (s) {
            case "loading":
                status.setText("Preparando…");
                readout.setBackgroundColor(DARK);
                main.setText("Desactivar");
                main.setBackgroundColor(RED);
                break;
            case "listening":
                status.setText("● Escuchando");
                status.setTextColor(Color.rgb(60, 207, 126));
                readout.setBackgroundColor(DARK);
                main.setText("Desactivar");
                main.setBackgroundColor(RED);
                break;
            case "alarm":
                status.setText("¡DESPACHO!");
                status.setTextColor(Color.WHITE);
                readout.setBackgroundColor(RED);
                main.setText("APAGAR ALARMA");
                main.setBackgroundColor(Color.BLACK);
                break;
            case "paused":
                status.setText("En pausa");
                status.setTextColor(Color.WHITE);
                readout.setBackgroundColor(DARK);
                main.setText("Activar escucha");
                main.setBackgroundColor(GREEN);
                break;
            case "error":
                status.setText("Error");
                status.setTextColor(Color.WHITE);
                readout.setBackgroundColor(DARK);
                main.setText("Reintentar");
                main.setBackgroundColor(GREEN);
                break;
            default:
                status.setText("Desactivada");
                status.setTextColor(Color.WHITE);
                readout.setBackgroundColor(testing ? RED : DARK);
                main.setText("Activar escucha");
                main.setBackgroundColor(GREEN);
        }
        heard.setText("error".equals(s) ? ListenService.error
                : ListenService.lastHeard.isEmpty() ? "" : "«" + ListenService.lastHeard + "»");
        String log = Prefs.log(this);
        logView.setText(log.isEmpty() ? "Aún no hay ninguna." : log);

        List<String> todo = new ArrayList<>();
        PowerManager pm = getSystemService(PowerManager.class);
        boolean batteryOk = pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
        battery.setVisibility(batteryOk ? android.view.View.GONE : android.view.View.VISIBLE);
        if (!batteryOk) todo.add("• Quita el ahorro de batería (botón de abajo).");
        boolean fsOk = true;
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            fsOk = nm == null || nm.canUseFullScreenIntent();
        }
        fullScreen.setVisibility(fsOk ? android.view.View.GONE : android.view.View.VISIBLE);
        if (!fsOk) todo.add("• Permite la alarma a pantalla completa (botón de abajo).");
        todo.add("• Activa la escucha con la app abierta; luego puedes bloquear el teléfono.");
        todo.add("• Deja la notificación «Alerta despacho» visible: si la cierras, deja de escuchar.");
        hint.setText(String.join("\n", todo));
    }

    private void onMain() {
        String s = ListenService.state;
        if ("alarm".equals(s)) {
            startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_DISMISS));
        } else if ("listening".equals(s) || "loading".equals(s)) {
            startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_STOP));
        } else if ("paused".equals(s)) {
            startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_RESUME));
        } else {
            if (!askPermissions(true)) return;
            startListening();
        }
    }

    private void startListening() {
        Intent i = new Intent(this, ListenService.class).setAction(ListenService.ACTION_START);
        startForegroundService(i);
    }

    /** Devuelve true si ya están todos los permisos. */
    private boolean askPermissions(boolean thenStart) {
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        if (need.isEmpty()) return true;
        startAfterPerms = thenStart;
        requestPermissions(need.toArray(new String[0]), REQ_PERMS);
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_PERMS) return;
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (!mic) {
            heard.setText("Sin permiso de micrófono la app no puede escuchar. Actívalo en Ajustes > Apps > Alerta despacho > Permisos.");
            return;
        }
        if (startAfterPerms) startListening();
        startAfterPerms = false;
    }

    private void testAlarm() {
        if ("alarm".equals(ListenService.state) || testing) return;
        testing = true;
        Siren.start(this);
        handler.postDelayed(() -> {
            if (!"alarm".equals(ListenService.state)) Siren.stop(this);
            testing = false;
        }, 3000);
    }

    private void openBattery() {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    private void openFullScreen() {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {
            }
        }
    }

    // ---- utilidades de interfaz ----
    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s, 17, true);
        t.setPadding(0, dp(20), 0, dp(4));
        return t;
    }

    private Button bigButton(String s, int color) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(18);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64));
        lp.topMargin = dp(12);
        b.setLayoutParams(lp);
        return b;
    }
}
