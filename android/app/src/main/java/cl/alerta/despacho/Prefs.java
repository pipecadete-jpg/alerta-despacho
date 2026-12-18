package cl.alerta.despacho;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class Prefs {
    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("alerta", Context.MODE_PRIVATE);
    }

    public static String phrases(Context c) {
        return sp(c).getString("phrases", "base cinco cinco");
    }

    public static void setPhrases(Context c, String v) {
        sp(c).edit().putString("phrases", v).apply();
    }

    public static boolean autoResume(Context c) {
        return sp(c).getBoolean("auto", false);
    }

    public static void setAutoResume(Context c, boolean v) {
        sp(c).edit().putBoolean("auto", v).apply();
    }

    /** Modo radio: el reconocedor busca solo las palabras de la frase (más sensible con audio de radio). */
    public static boolean radioMode(Context c) {
        return sp(c).getBoolean("radio", true);
    }

    public static void setRadioMode(Context c, boolean v) {
        sp(c).edit().putBoolean("radio", v).apply();
    }

    public static String log(Context c) {
        return sp(c).getString("log", "");
    }

    public static void addLog(Context c, String heard) {
        String time = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(new Date());
        String line = time + " — «" + heard + "»";
        String old = log(c);
        String all = old.isEmpty() ? line : line + "\n" + old;
        String[] lines = all.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, 30); i++) {
            if (i > 0) sb.append("\n");
            sb.append(lines[i]);
        }
        sp(c).edit().putString("log", sb.toString()).apply();
    }

    public static void clearLog(Context c) {
        sp(c).edit().remove("log").apply();
    }
}
