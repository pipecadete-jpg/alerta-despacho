package cl.alerta.despacho;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Compara lo que se oyó con las frases configuradas.
 * "base cinco cinco", "base 55" y "base cincuenta y cinco" quedan todas como "base55".
 */
public final class Matcher {
    private static final Map<String, Integer> U = new HashMap<>();
    private static final Map<String, Integer> T = new HashMap<>();

    static {
        String[] u = {"cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve",
                "diez", "once", "doce", "trece", "catorce", "quince", "dieciseis", "diecisiete",
                "dieciocho", "diecinueve", "veinte", "veintiuno", "veintidos", "veintitres",
                "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve"};
        for (int i = 0; i < u.length; i++) U.put(u[i], i);
        U.put("un", 1);
        U.put("una", 1);
        U.put("veintiun", 21);
        String[] t = {"treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa"};
        for (int i = 0; i < t.length; i++) T.put(t[i], 30 + i * 10);
    }

    private Matcher() {}

    public static String norm(String s) {
        if (s == null) return "";
        String x = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^a-z0-9ñ ]+", " ")
                .trim();
        if (x.isEmpty()) return "";
        String[] w = x.split("\\s+");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < w.length; i++) {
            String k = w[i];
            if (T.containsKey(k)) {
                int n = T.get(k);
                if (i + 2 < w.length && w[i + 1].equals("y") && U.containsKey(w[i + 2]) && U.get(w[i + 2]) < 10) {
                    n += U.get(w[i + 2]);
                    i += 2;
                }
                out.append(n);
            } else if (U.containsKey(k)) {
                out.append(U.get(k));
            } else {
                out.append(k);
            }
        }
        return out.toString();
    }

    public static List<String> phrases(String raw) {
        List<String> list = new ArrayList<>();
        if (raw == null) return list;
        for (String p : raw.split(",")) {
            String n = norm(p);
            if (n.length() >= 3) list.add(n);
        }
        return list;
    }

    /** Devuelve true si el texto oído contiene alguna de las frases. */
    public static boolean matches(String heard, String rawPhrases) {
        String h = norm(heard);
        if (h.isEmpty()) return false;
        for (String p : phrases(rawPhrases)) {
            if (containsWhole(h, p)) return true;
        }
        return false;
    }

    /** Como contains(), pero «base5» no coincide dentro de «base55». */
    private static boolean containsWhole(String h, String p) {
        int from = 0;
        while (true) {
            int i = h.indexOf(p, from);
            if (i < 0) return false;
            int end = i + p.length();
            boolean okStart = i == 0 || !Character.isDigit(p.charAt(0)) || !Character.isDigit(h.charAt(i - 1));
            boolean okEnd = end == h.length() || !Character.isDigit(p.charAt(p.length() - 1)) || !Character.isDigit(h.charAt(end));
            if (okStart && okEnd) return true;
            from = i + 1;
        }
    }
}
