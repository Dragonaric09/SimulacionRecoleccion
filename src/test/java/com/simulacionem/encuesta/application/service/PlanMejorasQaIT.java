package com.simulacionem.encuesta.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulacionem.SimulacionEmApplication;
import com.simulacionem.analitica.application.service.AnalisisExploratorioService;
import com.simulacionem.analitica.application.service.AnalyticsService;
import com.simulacionem.analitica.application.service.EmployerCrossService;
import com.simulacionem.analitica.application.service.EmployerDashboardService;
import com.simulacionem.analitica.application.service.EmployerFilters;
import com.simulacionem.analitica.application.service.TituladosCrossService;
import com.simulacionem.analitica.application.service.TituladosFilter;
import com.simulacionem.encuesta.application.dto.ImportIssueDto;
import com.simulacionem.encuesta.application.dto.ImportReportDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Verificación explícita con los anexos privados de QA. Ejecutar sobre PostgreSQL de prueba vacío. */
@SpringBootTest(classes = SimulacionEmApplication.class)
@ActiveProfiles("dev")
@Transactional
class PlanMejorasQaIT {
    @Autowired CsvImportService importer;
    @Autowired AnalyticsService analytics;
    @Autowired TituladosCrossService graduates;
    @Autowired EmployerCrossService employers;
    @Autowired EmployerDashboardService dashboard;
    @Autowired AnalisisExploratorioService exploratory;

    @Test
    void recalcularActividadTres() throws Exception {
        var t = load("TITULADOS");
        var e = load("EMPLEADORES");
        var id = t.datasetId();
        var f = TituladosFilter.none();
        var ef = EmployerFilters.of(e.datasetId(), List.of(), List.of());
        var output = new LinkedHashMap<String, Object>();
        output.put("titulados", totals(t));
        output.put("empleadores", totals(e));
        var projection = dashboard.dashboard(ef).hiringProbability();
        output.put("proyeccion", projection);
        output.put("promedios", analytics.employmentDashboard(id, f).summary().numericAverages());
        var e1 = exploratory.analizar(id, f, "situacion_laboral_actual", "interes_posgrado", "anios_vida_profesional");
        var e2 = exploratory.analizar(id, f, "area_posgrado_interes", "financiamiento_posgrado_cursado", "anios_vida_profesional");
        output.put("E1", e1.bases());
        output.put("E2", e2.bases());
        output.put("resumenE1", e1.global());
        output.put("resumenE2", e2.global());
        output.put("C1", graduates.cross(id, f, "sector_trabajo", "remuneracion_rango").test());
        output.put("C2", graduates.cross(id, f, "financiamiento_posgrado_cursado", "formacion_complementaria_nivel").test());
        output.put("C3", graduates.cross(id, f, "tiene_formacion_complementaria", "interes_posgrado").test());
        output.put("C4", graduates.cross(id, f, "situacion_laboral_actual", "interes_posgrado").test());
        output.put("C5", employers.cross(ef, "tipo_organizacion", "contrato_titulados_ultimos_5_anios").test());
        output.put("C6", graduates.cross(id, f, "satisfaccion_formacion", "concordancia_formacion_requerimientos").test());
        output.put("C7", graduates.cross(id, f, "situacion_laboral_actual", "satisfaccion_formacion").test());
        output.put("C8", graduates.cross(id, f, "satisfaccion_formacion", "pertinencia_trabajo_formacion").test());
        output.put("C9", employers.cross(ef, "contrato_titulados_ultimos_5_anios", "valoracion_formacion_1").test());
        output.put("C10", graduates.cross(id, f, "rubro_trabajo_actual", "remuneracion_rango").test());
        output.put("P1", graduates.cross(id, age("31 - 34 años"), "satisfaccion_formacion", "concordancia_formacion_requerimientos").test());
        output.put("P2", graduates.cross(id, age("27 - 30 años"), "sector_trabajo", "remuneracion_rango").test());
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(Path.of("target/qa-grupo2.json").toFile(), output);
        assertThat(t.rowsRead()).isEqualTo(184);
        assertThat(t.rowsValid()).isEqualTo(179);
        assertThat(t.duplicates()).isEqualTo(5);
        assertThat(e.rowsRead()).isEqualTo(80);
        assertThat(e.rowsValid()).isEqualTo(77);
        assertThat(e.duplicates()).isEqualTo(3);
        assertThat(projection.answered()).isEqualTo(77);
        assertThat(duplicates(t)).containsExactly(5, 30, 51, 52, 71);
        assertThat(duplicates(e)).containsExactly(18, 20, 23);
        assertThat(e1.bases().nXY()).isEqualTo(179);
        assertThat(e1.bases().nZ()).isEqualTo(174);
        assertThat(e1.bases().exclusions()).extracting(x -> x.count()).containsExactlyInAnyOrder(2L, 3L);
    }

    private List<Integer> duplicates(ImportReportDto report) {
        return report.issues().stream().filter(i -> i.code().equals("RESPUESTA_DUPLICADA"))
                .map(ImportIssueDto::row).toList();
    }

    private TituladosFilter age(String range) {
        return new TituladosFilter(null, null, null, null, null, List.of(range), null, null, null);
    }

    private Map<String, Object> totals(ImportReportDto report) {
        return Map.of("leidas", report.rowsRead(), "validas", report.rowsValid(), "errores", report.errors(),
                "duplicadas", report.issues().stream().filter(i -> i.code().equals("RESPUESTA_DUPLICADA"))
                        .map(ImportIssueDto::message).toList());
    }

    private ImportReportDto load(String survey) throws Exception {
        Path file;
        try (var paths = Files.list(Path.of("docs/datos-originales"))) {
            var matches = paths.filter(p -> {
                String name = p.getFileName().toString().toUpperCase(Locale.ROOT);
                return !name.startsWith("~$") && name.contains(survey) && name.endsWith(".XLSX");
            }).toList();
            assertThat(matches).hasSize(1);
            file = matches.getFirst();
        }
        // La misma conversión que workbookCsv.ts, sin guardar CSV con datos personales.
        var process = new ProcessBuilder("node", "-e", """
                const XLSX = require('./frontend/node_modules/xlsx-js-style');
                const w = XLSX.readFile(process.argv[1]);
                process.stdout.write(XLSX.utils.sheet_to_csv(w.Sheets[w.SheetNames[0]],
                  { FS: ',', RS: '\\n', rawNumbers: true, blankrows: false }));
                """, file.toString()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        byte[] bytes = process.getInputStream().readAllBytes();
        assertThat(process.waitFor()).isZero();
        return importer.importFile(new MockMultipartFile("file", survey + ".csv", "text/csv", bytes));
    }
}
