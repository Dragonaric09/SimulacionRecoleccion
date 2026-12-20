package com.simulacionem.encuesta.application.service;

import java.util.Locale;
import java.util.Set;

/** Mismos marcadores de ausencia en la importación y los desgloses de valores numéricos. */
public final class NumericResponse {
    private static final Set<String> MISSING = Set.of("", "no aplica", "no corresponde", "n/a", "na",
            "no sabe", "no responde", "sin respuesta", "-");

    private NumericResponse() {}

    public static boolean isMissing(String value) {
        return value == null || MISSING.contains(value.replace('\u00a0', ' ').strip().toLowerCase(Locale.ROOT));
    }
}
