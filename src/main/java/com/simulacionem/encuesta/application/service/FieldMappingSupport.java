package com.simulacionem.encuesta.application.service;

import org.apache.commons.csv.CSVRecord;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class FieldMappingSupport {
    /** Límite de las memorias de normalización; los encabezados son pocos, así que casi nunca se alcanza. */
    private static final int CACHE_LIMIT = 20_000;
    private static final Map<String, String> MATCHABLE_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> PERSONAL_CACHE = new ConcurrentHashMap<>();

    private FieldMappingSupport() { }

    static Map<String, Object> baseValues(List<String> headers, CSVRecord record) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String header = clean(headers.get(i));
            String value = i < record.size() ? clean(record.get(i)) : null;
            if (header == null || value == null || isPersonal(header)) continue;
            values.put("column_" + (i + 1), value);
        }
        return values;
    }

    static void putKnown(Map<String, Object> values, List<String> headers, CSVRecord record, String key, String fragment) {
        String value = firstValue(headers, record, fragment);
        if (value != null) values.put(key, value);
    }

    static void applyMappings(Map<String, Object> values, List<String> headers, CSVRecord record,
                              List<FieldMappingDefinition> definitions, List<MappingIssue> issues) {
        for (FieldMappingDefinition definition : definitions) {
            switch (definition.kind()) {
                case TEXT, CATEGORY, LIKERT -> putKnown(values, headers, record, definition.key(), definition.headerFragment());
                case MULTI_CATEGORY -> putMultiple(values, headers, record, definition.key(), definition.headerFragment());
                case BOOLEAN -> normalizeBoolean(values, headers, record, definition.key(), definition.headerFragment());
                case NUMBER -> normalizeNumber(values, headers, record, definition.key(), definition.headerFragment(), issues);
                case LABOR_STATUS -> normalizeLaborStatus(values, headers, record, definition.headerFragment());
            }
        }
    }

    /**
     * Casillas de verificación. MS Forms exporta algunas como arreglo JSON (["Desarrollo","Computo"]); se
     * guardan con el separador «; » que usa el resto del sistema para respuestas múltiples.
     */
    static void putMultiple(Map<String, Object> values, List<String> headers, CSVRecord record, String key, String fragment) {
        String value = firstValue(headers, record, fragment);
        if (value == null) return;
        if (value.startsWith("[") && value.endsWith("]")) {
            List<String> options = new java.util.ArrayList<>();
            java.util.regex.Matcher quoted = JSON_STRING.matcher(value);
            while (quoted.find()) {
                String option = clean(quoted.group(1).replace("\\\"", "\""));
                if (option != null) options.add(option);
            }
            if (!options.isEmpty()) value = String.join("; ", options);
        }
        values.put(key, value);
    }

    private static final java.util.regex.Pattern JSON_STRING = java.util.regex.Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");

    static void normalizeBoolean(Map<String, Object> values, List<String> headers, CSVRecord record, String key, String fragment) {
        String value = firstValue(headers, record, fragment);
        if (value == null) return;
        String normalized = clean(value).toLowerCase(Locale.ROOT);
        if (normalized.equals("si") || normalized.equals("sí")) values.put(key, true);
        else if (normalized.equals("no")) values.put(key, false);
        else values.put(key, value);
    }

    static void normalizeLaborStatus(Map<String, Object> values, List<String> headers, CSVRecord record, String fragment) {
        String value = firstValue(headers, record, fragment);
        if (value == null) return;
        String normalized = clean(value).toLowerCase(Locale.ROOT)
                .replace("á", "a").replace("é", "e").replace("í", "i")
                .replace("ó", "o").replace("ú", "u");
        if (normalized.contains("trabaj") && (normalized.contains("organizacion") || normalized.contains("empresa"))) {
            values.put("situacion_laboral_actual", "Trabaja en una organización");
        } else if (normalized.contains("emprend")) {
            values.put("situacion_laboral_actual", "Emprendimiento propio");
        } else if (normalized.contains("busqueda") || normalized.contains("desemple")
                || normalized.contains("no trabaja") || normalized.contains("no trabajo")) {
            values.put("situacion_laboral_actual", "En búsqueda laboral");
        } else {
            values.put("situacion_laboral_actual", value);
        }
    }

    static void normalizeNumber(Map<String, Object> values, List<String> headers, CSVRecord record, String key, String fragment, List<MappingIssue> issues) {
        String value = firstValue(headers, record, fragment);
        if (value == null) return;
        String normalized = clean(value).toLowerCase(Locale.ROOT)
                .replace("á", "a").replace("é", "e").replace("í", "i")
                .replace("ó", "o").replace("ú", "u");
        if (NumericResponse.isMissing(normalized)) return;
        boolean year = key.equals("anio_titulacion") || key.equals("anio_inicio_operaciones");
        Double parsed = year ? calendarYear(normalized) : yearsOrNumber(normalized);
        if (parsed != null) {
            values.put(key, parsed);
        } else {
            issues.add(new MappingIssue((int) record.getRecordNumber() + 1, indexOf(headers, fragment) + 1, fragment, value,
                    "ADVERTENCIA", "NUMERO_NO_RECONOCIDO",
                    "Fila " + (record.getRecordNumber() + 1) + ". Valor no válido para «" + fragment + "». "
                            + (year ? "Usa un año de cuatro cifras, sin superar el año actual."
                            : "Usa una cantidad entre 0 y 100 años. Se omitió la celda del cálculo.")));
        }
    }

    private static Double calendarYear(String text) {
        if (!text.matches("\\d{4}(?:[.,]0+)?")) return null;
        int year = Integer.parseInt(text.substring(0, 4));
        return year >= 1000 && year <= java.time.Year.now().getValue() ? (double) year : null;
    }

    private static final java.util.regex.Pattern FIRST_NUMBER = java.util.regex.Pattern.compile("\\d+(?:[.,]\\d+)?");

    /**
     * Número de una respuesta abierta de tiempo, en años: «3», «2,5», «1 año», «6 meses» (0,5), «Unos 3 meses».
     * «Ninguno», «nada» o «nunca» sin cifras valen 0. Devuelve null si no hay una cantidad reconocible.
     */
    static Double yearsOrNumber(String normalized) {
        java.util.regex.Matcher number = FIRST_NUMBER.matcher(normalized);
        if (!number.find()) {
            return normalized.matches(".*\\b(ningun[oa]?|nada|nunca|cero)\\b.*") ? 0.0 : null;
        }
        // Las exportaciones antiguas admiten unidades explícitas, pero no signos negativos, rangos ni códigos.
        String prefix = normalized.substring(0, number.start()).trim();
        if (!prefix.matches("(?:unos?|aprox\\.?|aproximadamente|cerca de|alrededor de|hace)?")) return null;
        double value = Double.parseDouble(number.group().replace(',', '.'));
        if (!Double.isFinite(value)) return null;
        String unit = normalized.substring(number.end()).trim().replaceFirst(" +-[ ]+[^0-9]+$", "");
        if (!unit.matches("(?:años?|anos?|anios?|mes(?:es)?|semanas?|dias?)?\\.?")) return null;
        double years = unit.startsWith("mes") ? value / 12 : unit.startsWith("semana") ? value / 52
                : unit.startsWith("dia") ? value / 365 : value;
        return years > 100 ? null : Math.round(years * 100) / 100.0;
    }

    static String firstValue(List<String> headers, CSVRecord record, String fragment) {
        String wanted = clean(fragment);
        for (int i = 0; i < headers.size() && i < record.size(); i++) {
            String header = clean(headers.get(i));
            if (header != null && matchable(header).contains(matchable(wanted))) {
                String value = clean(record.get(i));
                if (value != null) return value;
            }
        }
        return null;
    }

    static int indexOf(List<String> headers, String fragment) {
        String wanted = clean(fragment);
        for (int i = 0; i < headers.size(); i++) {
            String header = clean(headers.get(i));
            if (header != null && matchable(header).contains(matchable(wanted))) return i;
        }
        return -1;
    }

    /** Recorte con el espacio duro (U+00A0) de MS Forms convertido en espacio normal. */
    static String clean(String value) {
        if (value == null) return null;
        String result = value.replace(' ', ' ').trim();
        return result.isEmpty() ? null : result;
    }


    /**
     * Datos personales o de identificación que nunca se analizan ni se muestran: correo, nombres,
     * teléfono, LinkedIn, NIT, razón social, nombre comercial, dirección, representante y página web.
     * Es la única lista del proyecto; la comparación ignora acentos y mayúsculas.
     */
    static boolean isPersonal(String header) {
        if (header == null) return false;
        if (PERSONAL_CACHE.size() > CACHE_LIMIT) PERSONAL_CACHE.clear();
        return PERSONAL_CACHE.computeIfAbsent(header, FieldMappingSupport::isPersonalUncached);
    }

    private static boolean isPersonalUncached(String header) {
        String value = matchable(header);
        return value.contains("celular") || value.contains("e-mail") || value.contains("consentimiento informado")
                || value.contains("correo") || value.contains("email") || value.contains("nombre") || value.contains("apellido")
                || value.contains("razon social") || value.contains("direccion") || value.contains("telefon")
                || value.contains("whatsapp") || value.contains("linkedin") || value.contains("representante")
                || value.contains("pagina web") || value.matches(".*\\bnit\\b.*");
    }

    /**
     * Forma comparable de un texto (sin acentos, minúsculas, espacios simples). Se memoriza porque el mismo
     * encabezado se compara en cada una de las filas de un archivo grande.
     */
    static String matchable(String value) {
        if (value == null) return "";
        if (MATCHABLE_CACHE.size() > CACHE_LIMIT) MATCHABLE_CACHE.clear();
        return MATCHABLE_CACHE.computeIfAbsent(value, FieldMappingSupport::matchableUncached);
    }

    private static String matchableUncached(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }

    record MappingIssue(Integer row, Integer column, String columnName, String originalValue,
                        String severity, String code, String message) { }
}
