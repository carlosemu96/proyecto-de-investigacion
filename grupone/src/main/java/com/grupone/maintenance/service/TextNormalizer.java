package com.grupone.maintenance.service;

import java.text.Normalizer;
import java.util.Locale;

/** Utilidades para comparar textos ignorando mayusculas, acentos, espacios y signos. */
public final class TextNormalizer {

    private TextNormalizer() {
    }

    /** Clave de comparacion: "Mann-Filter", "MANN FILTER" y "mann filter" producen "mannfilter". */
    public static String key(String value) {
        if (value == null) {
            return "";
        }
        String noAccents = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noAccents.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Elimina espacios al inicio, al final y repetidos. */
    public static String compact(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }

    /** Elimina espacios sobrantes; si todo esta en minusculas, capitaliza cada palabra. */
    public static String displayName(String value) {
        if (value == null) {
            return "";
        }
        String compact = value.trim().replaceAll("\\s+", " ");
        if (!compact.isEmpty() && compact.equals(compact.toLowerCase(Locale.ROOT))) {
            StringBuilder sb = new StringBuilder();
            for (String word : compact.split(" ")) {
                if (!sb.isEmpty()) {
                    sb.append(' ');
                }
                sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
            return sb.toString();
        }
        return compact;
    }
}
