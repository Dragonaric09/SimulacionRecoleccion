package com.simulacionem.analitica;

import com.simulacionem.analitica.application.dto.CompetenceAverageDto;
import com.simulacionem.analitica.application.dto.EmploymentProfileDto;
import com.simulacionem.analitica.application.dto.CategoryDistributionDto;
import com.simulacionem.analitica.application.dto.AnalyticsSummaryDto;
import com.simulacionem.encuesta.infrastructure.persistence.entity.SurveyResponseEntity;
import com.simulacionem.analitica.application.service.AnalyticsService;
import com.simulacionem.encuesta.infrastructure.persistence.entity.CompetenceCatalogEntity;
import com.simulacionem.encuesta.infrastructure.persistence.entity.CompetenceRatingEntity;
import com.simulacionem.encuesta.infrastructure.persistence.entity.DatasetImportEntity;
import com.simulacionem.encuesta.infrastructure.persistence.repository.CompetenceRatingRepository;
import com.simulacionem.encuesta.infrastructure.persistence.repository.DatasetImportRepository;
import com.simulacionem.encuesta.infrastructure.persistence.repository.SurveyResponseRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnalyticsServiceStatisticsTest {
    @Test
    void cuentaUnaVezPorPersonaYConservaLasComasInternas() {
        UUID id = UUID.randomUUID();
        AnalyticsService analytics = titulados(id, List.of(
                Map.of("asignaturas_ventaja", "Tecnologia Redes Avanzadas; Tecnología Redes Avanzadas; Básicas (Física, Calculo, Algebras)",
                        "interes_posgrado", true, "area_posgrado_interes", "IA; Inteligencia artificial; Robótica"),
                Map.of("asignaturas_ventaja", "BASE DE DATOS; Base de Datos",
                        "interes_posgrado", true, "area_posgrado_interes", "IA;"),
                Map.of("asignaturas_ventaja", "; ;", "interes_posgrado", true, "area_posgrado_interes", "No sabe;")));

        var distributions = analytics.summary(id, "TITULADOS", List.of("asignaturas_ventaja", "area_posgrado_interes")).distributions();
        var courses = distributions.get("asignaturas_ventaja");
        assertThat(courses.validCount()).isEqualTo(2);
        assertThat(courses.counts()).containsEntry("Tecnología Redes Avanzadas", 1L)
                .containsEntry("Básicas (Física, Calculo, Algebras)", 1L).containsEntry("Base de Datos", 1L)
                .doesNotContainKeys("Tecnologia Redes Avanzadas", "BASE DE DATOS");
        assertThat(courses.percentages()).containsEntry("Base de Datos", 50.0);
        var areas = distributions.get("area_posgrado_interes");
        assertThat(areas.validCount()).isEqualTo(2);
        assertThat(areas.counts()).containsExactlyInAnyOrderEntriesOf(Map.of("Inteligencia artificial", 2L, "Robótica", 1L));
        var rows = analytics.exploratoryRows(id, null, "area_posgrado_interes", "genero", "anios_vida_profesional").rows();
        assertThat(rows.get(0).x()).isEqualTo("Inteligencia artificial; Robótica");
        assertThat(rows.get(1).x()).isEqualTo("Inteligencia artificial");
        assertThat(rows.get(2).x()).isNull();
    }

    @Test
    void usaLasMismasRamasEnResumenCruceYExploratorio() {
        UUID id = UUID.randomUUID();
        AnalyticsService analytics = titulados(id, List.of(
                Map.of("genero", "Mujer", "situacion_laboral_actual", "Emprendimiento propio",
                        "satisfaccion_emprendimiento", "Satisfecho", "tiene_formacion_complementaria", true,
                        "financiamiento_posgrado_cursado", "Recursos propios"),
                Map.of("genero", "Hombre", "situacion_laboral_actual", "En búsqueda laboral",
                        "satisfaccion_emprendimiento", "Insatisfecho", "tiene_formacion_complementaria", false,
                        "financiamiento_posgrado_cursado", "Beca total", "es_primer_empleo", true)));

        for (String field : List.of("satisfaccion_emprendimiento", "financiamiento_posgrado_cursado", "es_primer_empleo")) {
            long expected = field.equals("es_primer_empleo") ? 0 : 1;
            assertThat(analytics.summary(id, "TITULADOS", List.of(field)).distributions().get(field).validCount()).isEqualTo(expected);
            assertThat(analytics.cross(id, "genero", field).validCount()).isEqualTo(expected);
            var scope = analytics.crossForAnalysis(id, field, "genero", null);
            assertThat(scope.validResponses()).isEqualTo(2);
            assertThat(scope.cross().validCount()).isEqualTo(expected);
            var exploratory = analytics.exploratoryRows(id, null, "genero", field, "anios_vida_profesional");
            assertThat(exploratory.rows().get(1).yApplies()).isFalse();
        }
    }

    private AnalyticsService titulados(UUID id, List<Map<String, Object>> payloads) {
        DatasetImportEntity dataset = mock(DatasetImportEntity.class);
        when(dataset.getSurveyType()).thenReturn("TITULADOS");
        when(dataset.getId()).thenReturn(id);
        DatasetImportRepository datasets = mock(DatasetImportRepository.class);
        SurveyResponseRepository responses = mock(SurveyResponseRepository.class);
        when(datasets.findById(id)).thenReturn(Optional.of(dataset));
        when(responses.findByDataset_IdAndResponseStatus(id, "VALIDA")).thenReturn(IntStream.range(0, payloads.size())
                .mapToObj(i -> new SurveyResponseEntity(dataset, "TITULADOS", i + 1, "VALIDA", payloads.get(i))).toList());
        return new AnalyticsService(datasets, responses, mock(CompetenceRatingRepository.class));
    }

    @Test
    void ignoraValoresNulosAlConstruirPerfilDeEmpleabilidad() {
        UUID datasetId = UUID.randomUUID();
        DatasetImportEntity dataset = mock(DatasetImportEntity.class);
        when(dataset.getSurveyType()).thenReturn("TITULADOS");
        when(dataset.getId()).thenReturn(datasetId);
        Map<String, Object> incomplete = new HashMap<>();
        incomplete.put("anio_titulacion", null);
        incomplete.put("anios_vida_profesional", " 4 ");
        Map<String, Object> complete = new HashMap<>();
        complete.put("anio_titulacion", "2022");
        complete.put("anios_vida_profesional", "3");
        SurveyResponseEntity incompleteResponse = new SurveyResponseEntity(dataset, "TITULADOS", 2, "VALIDA", incomplete);
        SurveyResponseEntity completeResponse = new SurveyResponseEntity(dataset, "TITULADOS", 3, "VALIDA", complete);
        DatasetImportRepository datasets = mock(DatasetImportRepository.class);
        SurveyResponseRepository responses = mock(SurveyResponseRepository.class);
        CompetenceRatingRepository ratings = mock(CompetenceRatingRepository.class);
        when(datasets.findById(datasetId)).thenReturn(Optional.of(dataset));
        when(responses.findByDataset_IdAndResponseStatus(datasetId, "VALIDA")).thenReturn(List.of(incompleteResponse, completeResponse));

        EmploymentProfileDto result = new AnalyticsService(datasets, responses, ratings).employmentProfile(datasetId);

        assertThat(result.validResponses()).isEqualTo(2);
        assertThat(result.cohortPoints()).singleElement().satisfies(point -> {
            assertThat(point.graduationYear()).isEqualTo(2022);
            assertThat(point.professionalYears()).isEqualTo(3);
        });
    }

    @Test
    void excluyeNoObservadoYUsaDesviacionMuestral() {
        UUID datasetId = UUID.randomUUID();
        DatasetImportEntity dataset = mock(DatasetImportEntity.class);
        when(dataset.getSurveyType()).thenReturn("TITULADOS");
        CompetenceCatalogEntity competence = mock(CompetenceCatalogEntity.class);
        CompetenceRatingEntity observed = mock(CompetenceRatingEntity.class);
        CompetenceRatingEntity notObserved = mock(CompetenceRatingEntity.class);
        when(competence.getCode()).thenReturn("comunicacion");
        when(dataset.getId()).thenReturn(datasetId);
        when(competence.getName()).thenReturn("Comunicación oral y escrita");
        when(competence.getCompetenceGroup()).thenReturn("SOFT_SKILL");
        when(observed.getCompetence()).thenReturn(competence);
        when(observed.isNotObserved()).thenReturn(false);
        when(observed.getNumericValue()).thenReturn((short) 4);
        when(notObserved.getCompetence()).thenReturn(competence);
        when(notObserved.isNotObserved()).thenReturn(true);
        when(notObserved.getNumericValue()).thenReturn(null);

        DatasetImportRepository datasets = mock(DatasetImportRepository.class);
        SurveyResponseRepository responses = mock(SurveyResponseRepository.class);
        CompetenceRatingRepository ratings = mock(CompetenceRatingRepository.class);
        when(datasets.findById(datasetId)).thenReturn(Optional.of(dataset));
        when(ratings.findByResponse_Dataset_IdAndResponse_ResponseStatus(datasetId, "VALIDA"))
                .thenReturn(List.of(observed, notObserved));

        List<CompetenceAverageDto> result = new AnalyticsService(datasets, responses, ratings).competenceGaps(datasetId);

        assertThat(result).singleElement().satisfies(item -> {
            assertThat(item.validCount()).isEqualTo(1);
            assertThat(item.average()).isEqualTo(4.0);
            assertThat(item.standardDeviation()).isNull();
        });
    }

    @Test
    void normalizaRangosDeEdadYConservaLaBaseCompleta() {
        UUID datasetId = UUID.randomUUID();
        DatasetImportEntity dataset = mock(DatasetImportEntity.class);
        when(dataset.getSurveyType()).thenReturn("TITULADOS");
        when(dataset.getId()).thenReturn(datasetId);
        List<SurveyResponseEntity> rows = List.of(
                new SurveyResponseEntity(dataset, "TITULADOS", 1, "VALIDA", Map.of("edad_rango", "19 - 22 años")),
                new SurveyResponseEntity(dataset, "TITULADOS", 2, "VALIDA", Map.of("edad_rango", "23 - 26 años")),
                new SurveyResponseEntity(dataset, "TITULADOS", 3, "VALIDA", Map.of("edad_rango", "35 años o más")));
        DatasetImportRepository datasets = mock(DatasetImportRepository.class);
        SurveyResponseRepository responses = mock(SurveyResponseRepository.class);
        CompetenceRatingRepository ratings = mock(CompetenceRatingRepository.class);
        when(datasets.findById(datasetId)).thenReturn(Optional.of(dataset));
        when(responses.findByDataset_IdAndResponseStatus(datasetId, "VALIDA")).thenReturn(rows);

        CategoryDistributionDto distribution = new AnalyticsService(datasets, responses, ratings)
                .summary(datasetId, "TITULADOS", List.of("edad_rango"))
                .distributions().get("edad_rango");

        assertThat(distribution.counts()).containsEntry("19 - 22 años", 1L)
                .containsEntry("23 - 26 años", 1L)
                .containsEntry("35 años o más", 1L);
        assertThat(distribution.counts().values().stream().mapToLong(Long::longValue).sum())
                .isEqualTo(distribution.validCount());
    }

    @Test
    void normalizaPosDoctoradoSegunLaEtiquetaDelFormulario() {
        UUID datasetId = UUID.randomUUID();
        DatasetImportEntity dataset = mock(DatasetImportEntity.class);
        when(dataset.getSurveyType()).thenReturn("TITULADOS");
        when(dataset.getId()).thenReturn(datasetId);
        SurveyResponseEntity response = new SurveyResponseEntity(dataset, "TITULADOS", 1, "VALIDA",
                Map.of("tiene_formacion_complementaria", true, "formacion_complementaria_nivel", "Pos Doctorado"));
        DatasetImportRepository datasets = mock(DatasetImportRepository.class);
        SurveyResponseRepository responses = mock(SurveyResponseRepository.class);
        CompetenceRatingRepository ratings = mock(CompetenceRatingRepository.class);
        when(datasets.findById(datasetId)).thenReturn(Optional.of(dataset));
        when(responses.findByDataset_IdAndResponseStatus(datasetId, "VALIDA")).thenReturn(List.of(response));

        CategoryDistributionDto distribution = new AnalyticsService(datasets, responses, ratings)
                .summary(datasetId, "TITULADOS", List.of("formacion_complementaria_nivel"))
                .distributions().get("formacion_complementaria_nivel");

        assertThat(distribution.counts()).containsEntry("Posdoctorado", 1L);
        assertThat(distribution.counts().values().stream().mapToLong(Long::longValue).sum())
                .isEqualTo(distribution.validCount());
    }

    @Test
    void agrupaVariantesDeAreasDeTrabajoAntesDeContarlas() {
        UUID datasetId = UUID.randomUUID();
        DatasetImportEntity dataset = mock(DatasetImportEntity.class);
        when(dataset.getSurveyType()).thenReturn("TITULADOS");
        when(dataset.getId()).thenReturn(datasetId);
        List<SurveyResponseEntity> rows = List.of(
                new SurveyResponseEntity(dataset, "TITULADOS", 1, "VALIDA",
                        Map.of("situacion_laboral_actual", "Trabaja en una organización", "area_trabajo", "TI, Desarrollo | Cómputo")),
                new SurveyResponseEntity(dataset, "TITULADOS", 2, "VALIDA",
                        Map.of("situacion_laboral_actual", "Trabaja en una organización", "area_trabajo", "Tecnología, Desarrollo de software")),
                new SurveyResponseEntity(dataset, "TITULADOS", 3, "VALIDA",
                        Map.of("situacion_laboral_actual", "Trabaja en una organización", "area_trabajo", "BI, Seguridad informática")));
        DatasetImportRepository datasets = mock(DatasetImportRepository.class);
        SurveyResponseRepository responses = mock(SurveyResponseRepository.class);
        CompetenceRatingRepository ratings = mock(CompetenceRatingRepository.class);
        when(datasets.findById(datasetId)).thenReturn(Optional.of(dataset));
        when(responses.findByDataset_IdAndResponseStatus(datasetId, "VALIDA")).thenReturn(rows);

        CategoryDistributionDto distribution = new AnalyticsService(datasets, responses, ratings)
                .summary(datasetId, "TITULADOS", List.of("area_trabajo"))
                .distributions().get("area_trabajo");

        assertThat(distribution.counts()).containsEntry("Tecnologías de la información", 2L)
                .containsEntry("Desarrollo de software", 2L)
                .containsEntry("Datos y analítica", 1L)
                .containsEntry("Infraestructura y seguridad", 1L);
    }

    @Test
    void interpretaLaValoracionGlobalComoEscalaDeAcuerdoOrdenada() {
        UUID datasetId = UUID.randomUUID();
        DatasetImportEntity dataset = mock(DatasetImportEntity.class);
        when(dataset.getSurveyType()).thenReturn("TITULADOS");
        when(dataset.getId()).thenReturn(datasetId);
        List<SurveyResponseEntity> rows = List.of(
                new SurveyResponseEntity(dataset, "TITULADOS", 1, "VALIDA",
                        Map.of("satisfaccion_formacion", "TOTALMENTE EN DESACUERDO")),
                new SurveyResponseEntity(dataset, "TITULADOS", 2, "VALIDA",
                        Map.of("satisfaccion_formacion", "En desacuerdo")),
                new SurveyResponseEntity(dataset, "TITULADOS", 3, "VALIDA",
                        Map.of("satisfaccion_formacion", "DE ACUERDO")),
                new SurveyResponseEntity(dataset, "TITULADOS", 4, "VALIDA",
                        Map.of("satisfaccion_formacion", "Totalmente de acuerdo")));
        DatasetImportRepository datasets = mock(DatasetImportRepository.class);
        SurveyResponseRepository responses = mock(SurveyResponseRepository.class);
        CompetenceRatingRepository ratings = mock(CompetenceRatingRepository.class);
        when(datasets.findById(datasetId)).thenReturn(Optional.of(dataset));
        when(responses.findByDataset_IdAndResponseStatus(datasetId, "VALIDA")).thenReturn(rows);

        CategoryDistributionDto distribution = new AnalyticsService(datasets, responses, ratings)
                .summary(datasetId, "TITULADOS", List.of("satisfaccion_formacion"))
                .distributions().get("satisfaccion_formacion");

        assertThat(distribution.counts()).containsEntry("Totalmente en desacuerdo", 1L)
                .containsEntry("En desacuerdo", 1L)
                .containsEntry("De acuerdo", 1L)
                .containsEntry("Totalmente de acuerdo", 1L);
    }

    @Test
    void filtroTodosConservaLasDoceRespuestasValidas() {
        UUID datasetId = UUID.randomUUID();
        DatasetImportEntity dataset = mock(DatasetImportEntity.class);
        when(dataset.getSurveyType()).thenReturn("TITULADOS");
        when(dataset.getId()).thenReturn(datasetId);
        List<SurveyResponseEntity> rows = IntStream.rangeClosed(1, 12)
                .mapToObj(index -> new SurveyResponseEntity(dataset, "TITULADOS", index, "VALIDA",
                        Map.of("edad_rango", "23 - 26 años")))
                .toList();
        DatasetImportRepository datasets = mock(DatasetImportRepository.class);
        SurveyResponseRepository responses = mock(SurveyResponseRepository.class);
        CompetenceRatingRepository ratings = mock(CompetenceRatingRepository.class);
        when(datasets.findById(datasetId)).thenReturn(Optional.of(dataset));
        when(responses.findByDataset_IdAndResponseStatus(datasetId, "VALIDA")).thenReturn(rows);

        AnalyticsSummaryDto summary = new AnalyticsService(datasets, responses, ratings)
                .summary(datasetId, "TITULADOS", List.of("edad_rango"));

        assertThat(summary.totalResponses()).isEqualTo(12);
        assertThat(summary.validResponses()).isEqualTo(12);
    }

    /** Regresión: «Sin clasificar» (respuesta «No trabaja») y «Sin respuesta» también se pueden filtrar. */
    @Test
    void elFiltroDeSectorCubreATodasLasPersonas() {
        UUID datasetId = UUID.randomUUID();
        DatasetImportEntity dataset = mock(DatasetImportEntity.class);
        when(dataset.getSurveyType()).thenReturn("TITULADOS");
        when(dataset.getId()).thenReturn(datasetId);
        List<SurveyResponseEntity> rows = List.of(
                new SurveyResponseEntity(dataset, "TITULADOS", 1, "VALIDA", Map.of("genero", "Mujer", "sector_trabajo", "Público")),
                new SurveyResponseEntity(dataset, "TITULADOS", 2, "VALIDA", Map.of("genero", "Mujer", "sector_trabajo", "No trabaja")),
                new SurveyResponseEntity(dataset, "TITULADOS", 3, "VALIDA", Map.of("genero", "Hombre")));
        DatasetImportRepository datasets = mock(DatasetImportRepository.class);
        SurveyResponseRepository responses = mock(SurveyResponseRepository.class);
        when(datasets.findById(datasetId)).thenReturn(Optional.of(dataset));
        when(responses.findByDataset_IdAndResponseStatus(datasetId, "VALIDA")).thenReturn(rows);
        AnalyticsService service = new AnalyticsService(datasets, responses, mock(CompetenceRatingRepository.class));

        java.util.function.Function<String, Long> count = sector -> service.summary(datasetId, "TITULADOS", List.of("genero"),
                new com.simulacionem.analitica.application.service.TituladosFilter(null, null, List.of(), List.of(sector))).validResponses();

        assertThat(count.apply("Público")).isEqualTo(1);
        assertThat(count.apply("Sin clasificar")).isEqualTo(1);
        assertThat(count.apply("No trabaja")).isEqualTo(1);
        assertThat(count.apply("Sin respuesta")).isEqualTo(1);
    }

    /** Regresión H-05: una ruta de titulados no responde con un dataset de empleadores. */
    @Test
    void rechazaUnDatasetDeOtraEncuesta() {
        UUID datasetId = UUID.randomUUID();
        DatasetImportEntity dataset = mock(DatasetImportEntity.class);
        when(dataset.getSurveyType()).thenReturn("EMPLEADORES");
        when(dataset.getId()).thenReturn(datasetId);
        DatasetImportRepository datasets = mock(DatasetImportRepository.class);
        when(datasets.findById(datasetId)).thenReturn(Optional.of(dataset));
        AnalyticsService service = new AnalyticsService(datasets, mock(SurveyResponseRepository.class), mock(CompetenceRatingRepository.class));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.summary(datasetId, "TITULADOS", List.of("genero")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no corresponde a titulados");
    }
}
