package cl.alerta.despacho;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Compara lo que se oyó con las frases configuradas.
 * "base cinco cinco", "base 55" y "base cincuenta y cinco" quedan todas como "base55".
 * También arma la gramática del "modo radio" para que Vosk busque solo esas palabras.
 */
public final class Matcher {
    private static final Map<String, Integer> U = new HashMap<>();
    private static final Map<String, Integer> T = new HashMap<>();
    // Cómo se escriben los números en el vocabulario del modelo (con tildes).
    private static final String[] SPELL_U = {"cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete",
            "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince", "dieciséis", "diecisiete",
            "dieciocho", "diecinueve", "veinte", "veintiuno", "veintidós", "veintitrés", "veinticuatro",
            "veinticinco", "veintiséis", "veintisiete", "veintiocho", "veintinueve"};
    private static final String[] SPELL_T = {"treinta", "cuarenta", "cincuenta", "sesenta", "setenta",
            "ochenta", "noventa"};

    static {
        for (int i = 0; i < SPELL_U.length; i++) U.put(strip(SPELL_U[i]), i);
        U.put("un", 1);
        U.put("una", 1);
        U.put("veintiun", 21);
        for (int i = 0; i < SPELL_T.length; i++) T.put(SPELL_T[i], 30 + i * 10);
    }

    private Matcher() {}

    private static String strip(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    /** Palabras originales (minúsculas, con tildes). */
    private static String[] words(String s) {
        if (s == null) return new String[0];
        String x = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFC)
                .replaceAll("[^\\p{L}0-9 ]+", " ").trim();
        return x.isEmpty() ? new String[0] : x.split("\\s+");
    }

    /**
     * Tokens: las palabras quedan igual; cada grupo seguido de números queda como un solo
     * token de dígitos que empieza con '#'. Ej: "base cinco cinco" -> [base, #55].
     */
    private static List<String> tokens(String s) {
        String[] w = words(s);
        List<String> out = new ArrayList<>();
        StringBuilder num = new StringBuilder();
        for (int i = 0; i < w.length; i++) {
            String k = strip(w[i]);
            String digits = null;
            if (T.containsKey(k)) {
                int n = T.get(k);
                if (i + 2 < w.length && strip(w[i + 1]).equals("y") && U.containsKey(strip(w[i + 2]))
                        && U.get(strip(w[i + 2])) < 10) {
                    n += U.get(strip(w[i + 2]));
                    i += 2;
                }
                digits = String.valueOf(n);
            } else if (U.containsKey(k)) {
                digits = String.valueOf(U.get(k));
            } else if (k.matches("[0-9]+")) {
                digits = k;
            }
            if (digits != null) {
                num.append(digits);
            } else {
                if (num.length() > 0) {
                    out.add("#" + num);
                    num.setLength(0);
                }
                out.add(w[i]);
            }
        }
        if (num.length() > 0) out.add("#" + num);
        return out;
    }

    public static String norm(String s) {
        StringBuilder b = new StringBuilder();
        for (String t : tokens(s)) b.append(t.startsWith("#") ? t.substring(1) : strip(t));
        return b.toString().replaceAll("[^a-z0-9ñ]", "");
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

    /** Devuelve true si el texto oído contiene alguna de las frases (tolera un error pequeño). */
    public static boolean matches(String heard, String rawPhrases) {
        String h = norm(heard);
        if (h.isEmpty()) return false;
        for (String p : phrases(rawPhrases)) {
            if (containsWhole(h, p) || fuzzy(h, p)) return true;
        }
        return false;
    }

    /** Como contains(), pero «base5» no coincide dentro de «base55». */
    private static boolean containsWhole(String h, String p) {
        int from = 0;
        while (true) {
            int i = h.indexOf(p, from);
            if (i < 0) return false;
            if (boundsOk(h, p, i, i + p.length())) return true;
            from = i + 1;
        }
    }

    private static boolean boundsOk(String h, String p, int start, int end) {
        boolean okStart = start == 0 || !Character.isDigit(p.charAt(0)) || !Character.isDigit(h.charAt(start - 1));
        boolean okEnd = end == h.length() || !Character.isDigit(p.charAt(p.length() - 1)) || !Character.isDigit(h.charAt(end));
        return okStart && okEnd;
    }

    /**
     * Acepta una letra distinta, de más o de menos ("vase55" ~ "base55"),
     * pero los números tienen que ser exactamente los mismos.
     */
    private static boolean fuzzy(String h, String p) {
        if (p.length() < 6) return false;
        String pd = p.replaceAll("[^0-9]", "");
        for (int len = p.length() - 1; len <= p.length() + 1; len++) {
            for (int i = 0; i + len <= h.length(); i++) {
                String w = h.substring(i, i + len);
                if (!w.replaceAll("[^0-9]", "").equals(pd)) continue;
                if (!boundsOk(h, p, i, i + len)) continue;
                if (lev(w, p) <= 1) return true;
            }
        }
        return false;
    }

    private static int lev(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int c = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + c);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }

    // ---- Gramática para el modo radio ----

    private static String spell2(int n) {
        if (n < 30) return SPELL_U[n];
        String t = SPELL_T[n / 10 - 3];
        return n % 10 == 0 ? t : t + " y " + SPELL_U[n % 10];
    }

    /** Formas de decir un grupo de dígitos: "55" -> ["cinco cinco", "cincuenta y cinco"]. */
    private static List<String> sayings(String d) {
        List<String> out = new ArrayList<>();
        StringBuilder one = new StringBuilder();
        for (char c : d.toCharArray()) {
            if (one.length() > 0) one.append(' ');
            one.append(SPELL_U[c - '0']);
        }
        out.add(one.toString());
        if (d.length() == 2 && d.charAt(0) != '0') {
            String two = spell2(Integer.parseInt(d));
            if (!out.contains(two)) out.add(two);
        }
        if (d.length() == 3 && d.charAt(0) != '0') {
            // "123" -> "uno veintitrés" (como a veces se dice por radio)
            String mix = SPELL_U[d.charAt(0) - '0'] + " " + (d.charAt(1) == '0' ? "cero " + SPELL_U[d.charAt(2) - '0'] : spell2(Integer.parseInt(d.substring(1))));
            if (!out.contains(mix)) out.add(mix);
        }
        return out;
    }

    /** JSON para Vosk: todas las formas de decir cada frase + "[unk]" para todo lo demás. */
    public static String grammar(String raw) {
        Set<String> all = new LinkedHashSet<>();
        if (raw != null) {
            for (String phrase : raw.split(",")) {
                List<String> variants = new ArrayList<>();
                variants.add("");
                for (String t : tokens(phrase)) {
                    List<String> opts = t.startsWith("#") ? sayings(t.substring(1)) : java.util.Collections.singletonList(t);
                    List<String> next = new ArrayList<>();
                    for (String v : variants) for (String o : opts) next.add(v.isEmpty() ? o : v + " " + o);
                    variants = next;
                }
                for (String v : variants) if (!v.isEmpty()) all.add(v);
            }
        }
        if (all.isEmpty()) return null;
        StringBuilder b = new StringBuilder("[");
        for (String s : all) b.append('"').append(s.replace("\"", "")).append("\",");
        b.append("\"[unk]\"]");
        return b.toString();
    }
}
