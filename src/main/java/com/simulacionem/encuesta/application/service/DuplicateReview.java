package com.simulacionem.encuesta.application.service;

import org.apache.commons.csv.CSVRecord;

import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Índice privado de una carga. Solo los números de fila y el criterio salen del índice. */
final class DuplicateReview {
    record Match(int keptRow, String reason, boolean exclude) {}
    private record Key(String email, String phone, String organization, String size) {}
    private record Candidate(int row, OffsetDateTime time) {}
    private static final Comparator<Candidate> ORDER = Comparator
            .comparing(Candidate::time, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparingInt(Candidate::row);
    private final List<Integer> emails = new ArrayList<>();
    private final List<Integer> phones = new ArrayList<>();
    private final List<Integer> organizations = new ArrayList<>();
    private final boolean employers;
    private final Map<Key, List<Candidate>> groups = new HashMap<>();
    private final Map<String, Integer> contacts = new HashMap<>();
    private final Map<Integer, Match> matches = new HashMap<>();

    DuplicateReview(SurveyType type, List<String> headers) {
        employers = type == SurveyType.EMPLEADORES;
        for (int i = 0; i < headers.size(); i++) {
            String name = FieldMappingSupport.matchable(headers.get(i));
            if (employers) {
                if (name.contains("nombre de la empresa") || name.contains("nombre de la organizacion")
                        || name.contains("razon social") || name.contains("nombre comercial")) organizations.add(i);
            } else if (name.contains("correo") || name.contains("email") || name.contains("e-mail")) {
                if (name.contains("contacto")) emails.addFirst(i);
                else emails.add(i);
            } else if (name.contains("telefon") || name.contains("celular") || name.contains("whatsapp")) {
                phones.add(i);
            }
        }
    }

    boolean enabled() {
        return !emails.isEmpty() || !phones.isEmpty() || !organizations.isEmpty();
    }

    void accept(CSVRecord record, int row, OffsetDateTime time, Map<String, Object> values) {
        String org = first(record, organizations, DuplicateReview::organization);
        String email = first(record, emails, DuplicateReview::email);
        String phone = first(record, phones, DuplicateReview::phone);
        if (org == null && email == null && phone == null) return;
        // No fusionar organizaciones de tamaño distinto solo por similitud de su razón social.
        String size = employers ? String.valueOf(values.getOrDefault("tamano_organizacion", "")).strip().toLowerCase(Locale.ROOT) : "";
        groups.computeIfAbsent(new Key(email, phone, org, size), ignored -> new ArrayList<>()).add(new Candidate(row, time));
        // Una coincidencia parcial con otro contacto diferente requiere revisión humana.
        checkContact(email, row);
        checkContact(phone, row);
    }

    private void checkContact(String value, int row) {
        if (value == null) return;
        Integer previous = contacts.putIfAbsent(value, row);
        if (previous != null) matches.put(row, new Match(previous, "contacto parcial", false));
    }

    Map<Integer, Match> finish() {
        groups.forEach((key, rows) -> {
            if (rows.size() < 2) return;
            Candidate kept = rows.stream().max(ORDER).orElseThrow();
            String reason = employers ? "organización" : key.email() == null ? "teléfono"
                    : key.phone() == null ? "correo" : "correo y teléfono";
            matches.remove(kept.row());
            for (Candidate candidate : rows) {
                if (candidate != kept) matches.put(candidate.row(), new Match(kept.row(), reason, true));
            }
        });
        groups.clear();
        contacts.clear();
        return matches;
    }

    private static String first(CSVRecord record, List<Integer> columns, java.util.function.Function<String, String> parse) {
        for (int column : columns) {
            if (column >= record.size()) continue;
            String value = parse.apply(record.get(column).replace('\u00a0', ' ').strip().toLowerCase(Locale.ROOT));
            if (value != null) return value;
        }
        return null;
    }

    private static String email(String value) {
        if (!value.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) return null;
        return Set.of("anonymous", "anonimo", "anónimo", "sincorreo", "noreply").contains(value.split("@")[0])
                ? null : value;
    }

    private static String phone(String value) {
        if (!value.matches("[+0-9().\\s-]+")) return null;
        String digits = value.replaceAll("\\D", "").replaceFirst("^(?:00)?591(?=\\d{8}$)", "");
        return digits.matches("\\d{7,15}") && !digits.matches("(\\d)\\1+") && !digits.equals("12345678")
                ? digits : null;
    }

    private static String organization(String value) {
        // No usar la caché global de encabezados para los nombres de los informantes.
        String name = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace(".", "").replaceAll("[^a-z0-9]+", " ").trim()
                .replaceFirst(" (?:rl|r l|srl|s r l|sa|s a|corp|corporation)$", "");
        if (name.length() < 3 || name.matches("(.)\\1+") || Set.of("anonimo", "anonymous", "no aplica",
                "no corresponde", "sin nombre", "ninguna", "prefiero no responder", "sin respuesta",
                "no sabe", "confidencial", "reservado", "otro", "otros", "n a").contains(name)) return null;
        return name;
    }
}
