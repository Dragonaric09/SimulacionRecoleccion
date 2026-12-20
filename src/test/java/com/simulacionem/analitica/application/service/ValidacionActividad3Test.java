package com.simulacionem.analitica.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulacionem.analitica.application.dto.ExploratoryDto;
import com.simulacionem.analitica.application.dto.ExploratoryDto.Summary;
import com.simulacionem.analitica.application.service.EmployerVariableCatalog.Level;
import com.simulacionem.analitica.application.service.PruebaAsociacionService.ResultadoAsociacion;
import com.simulacionem.analitica.application.service.SeleccionPruebaEstadisticaService.ResultadoPrueba;
import com.simulacionem.analitica.application.usecase.EjecutarChiCuadradoUseCase;
import com.simulacionem.analitica.domain.model.ResultadoChiCuadrado;
import com.simulacionem.analitica.infrastructure.math.CommonsChiSquareAdapter;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Validación de la Actividad 3 (informe v2), escrita como pruebas automatizadas en Java.
 *
 * <p>Cada prueba entrega a un servicio de cálculo de SimulacionEM los mismos datos que usó la validación y compara su
 * salida con el valor esperado del <b>cálculo independiente</b> (Python y SciPy, Anexo B del informe), con las
 * tolerancias del informe. Los datos de prueba están en {@code src/test/resources/validacion/actividad3} y se generan
 * con {@code docs/anexo-actividad3-v2/pruebas-java/generar_fixtures.py}.</p>
 *
 * <p>Alcance: cubre lo que se calcula en memoria (pruebas de asociación, tablas conocidas, porcentajes, medidas
 * descriptivas y análisis exploratorio). La importación de archivos, los conteos hechos en SQL y la valoración de
 * empleadores dependen de la base de datos y se validaron por la API (hoja «Comprobaciones» del anexo en Excel).</p>
 */
@DisplayName("Validación de la Actividad 3: cálculo independiente frente a los servicios del sistema")
class ValidacionActividad3Test {

    private static final double ALFA = 0.05;
    /** Holgura numérica para comparar dobles que deben ser iguales. */
    private static final double EPS = 1e-9;
    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode datos(String archivo) {
        try (InputStream in = ValidacionActividad3Test.class.getResourceAsStream("/validacion/actividad3/" + archivo)) {
            if (in == null) throw new IllegalStateException("No se encontró el archivo de datos de prueba " + archivo);
            return JSON.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Stream<JsonNode> elementos(JsonNode arreglo) {
        return StreamSupport.stream(arreglo.spliterator(), false);
    }

    private static long[][] tabla(JsonNode nodo) {
        long[][] t = new long[nodo.size()][];
        for (int i = 0; i < nodo.size(); i++) {
            t[i] = new long[nodo.get(i).size()];
            for (int j = 0; j < nodo.get(i).size(); j++) t[i][j] = nodo.get(i).get(j).asLong();
        }
        return t;
    }

    /** Compara un valor del sistema con una comprobación del cálculo independiente: número con tolerancia, o igualdad. */
    private static void comprobar(SoftAssertions soft, String id, JsonNode check, Object actual) {
        String descripcion = id + " · " + check.get("dato").asText();
        JsonNode esperado = check.get("esperado");
        double tolerancia = check.get("tolerancia").asDouble();
        if (esperado.isNumber()) {
            if (actual == null) {
                soft.fail("%s: el sistema no devolvió un valor (esperado %s)", descripcion, esperado.asText());
                return;
            }
            soft.assertThat(((Number) actual).doubleValue()).as(descripcion).isCloseTo(esperado.asDouble(), within(tolerancia + EPS));
        } else if (esperado.isBoolean()) {
            soft.assertThat(actual).as(descripcion).isEqualTo(esperado.asBoolean());
        } else if (esperado.isNull()) {
            soft.assertThat(actual).as(descripcion).isNull();
        } else {
            soft.assertThat(String.valueOf(actual)).as(descripcion).isEqualTo(esperado.asText());
        }
    }

    /** Valores esperados que pueden ser nulos (medidas no calculables): nulo frente a nulo, o número con holgura. */
    private static void comprobarMedida(SoftAssertions soft, String descripcion, JsonNode esperado, Double actual) {
        if (esperado == null || esperado.isNull()) {
            soft.assertThat(actual).as(descripcion).isNull();
        } else if (actual == null) {
            soft.fail("%s: el sistema devolvió nulo (esperado %s)", descripcion, esperado.asText());
        } else {
            soft.assertThat(actual).as(descripcion).isCloseTo(esperado.asDouble(), within(EPS));
        }
    }

    // ================================================================== pruebas de asociación (sección 10.3)
    @Nested
    @DisplayName("Cruces C1 a C9 y ramas por permutación P1 y P2")
    class Cruces {

        private final PruebaAsociacionService servicio = new PruebaAsociacionService(new SeleccionPruebaEstadisticaService());

        static Stream<Arguments> casos() {
            return elementos(datos("cruces.json")).map(c -> Arguments.of(c.get("id").asText() + " · " + c.get("fila").asText() + " × " + c.get("columna").asText(), c));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("casos")
        void coincideConElCalculoIndependiente(String nombre, JsonNode caso) {
            ResultadoAsociacion r = servicio.analizar(tabla(caso.get("tabla")), Level.valueOf(caso.get("nivelFila").asText()),
                    Level.valueOf(caso.get("nivelColumna").asText()), ALFA);
            SoftAssertions soft = new SoftAssertions();
            for (JsonNode check : caso.get("comprobaciones")) {
                comprobar(soft, caso.get("id").asText(), check, valor(r, check.get("dato").asText()));
            }
            soft.assertAll();
        }

        private static Object valor(ResultadoAsociacion r, String dato) {
            return switch (dato) {
                case "n válido" -> r.n();
                case "prueba elegida", "regla de elección (Cochran)" -> r.nombrePrueba();
                case "método del valor p" -> r.metodoP();
                case "estadístico" -> r.estadistico();
                case "grados de libertad" -> r.gradosLibertad();
                case "valor p", "valor p: réplica exacta de la simulación del sistema", "valor p: simulación propia (100 000 réplicas)" -> r.pValor();
                case "tamaño del efecto" -> r.efecto();
                case "magnitud" -> r.magnitud();
                case "decisión con α = 0,05" -> r.significativo();
                default -> throw new IllegalArgumentException("Comprobación sin correspondencia: " + dato);
            };
        }
    }

    // ================================================================== tablas de resultado conocido (sección 4.5)
    @Nested
    @DisplayName("Tablas de resultado conocido")
    class TablasConocidas {

        private final SeleccionPruebaEstadisticaService seleccion = new SeleccionPruebaEstadisticaService();
        private final EjecutarChiCuadradoUseCase chiCuadrado = new EjecutarChiCuadradoUseCase(new CommonsChiSquareAdapter());

        static Stream<Arguments> casos() {
            return elementos(datos("tablas-conocidas.json")).map(c -> Arguments.of(c.get("nombre").asText(), c));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("casos")
        void reproduceElResultadoConocido(String nombre, JsonNode caso) {
            long[][] t = tabla(caso.get("tabla"));
            ResultadoChiCuadrado chi = chiCuadrado.ejecutar(t, ALFA);
            ResultadoPrueba prueba = seleccion.seleccionar(t, ALFA);
            SoftAssertions soft = new SoftAssertions();
            for (JsonNode check : caso.get("comprobaciones")) {
                Object actual = switch (check.get("dato").asText()) {
                    case "χ² publicado frente al servicio del sistema", "χ² calculado" -> chi.estadistico();
                    case "gl" -> chi.gradosLibertad();
                    case "p de χ²" -> chi.pValor();
                    case "prueba elegida" -> prueba.nombrePrueba();
                    case "p exacto", "p: réplica exacta de la simulación", "p de la prueba elegida" -> prueba.pValor();
                    default -> throw new IllegalArgumentException("Comprobación sin correspondencia: " + check.get("dato").asText());
                };
                comprobar(soft, nombre, check, actual);
            }
            soft.assertAll();
        }
    }

    // ================================================================== porcentajes de las tablas de frecuencias (sección 5.2)
    @Nested
    @DisplayName("Porcentajes de las tablas de frecuencias")
    class Frecuencias {

        static Stream<Arguments> casos() {
            return elementos(datos("frecuencias.json")).map(c -> Arguments.of(c.get("id").asText() + " · " + c.get("titulo").asText(), c));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("casos")
        void porcentajeSobreQuienesRespondieron(String nombre, JsonNode caso) {
            Map<String, Long> conteos = new LinkedHashMap<>();
            caso.get("categorias").forEach(c -> conteos.put(c.get("categoria").asText(), c.get("conteo").asLong()));
            Map<String, Double> porcentajes = DescriptiveStatistics.percentages(conteos, caso.get("base").asLong(), 2);
            SoftAssertions soft = new SoftAssertions();
            for (JsonNode c : caso.get("categorias")) {
                soft.assertThat(porcentajes.get(c.get("categoria").asText())).as(nombre + " · " + c.get("categoria").asText())
                        .isCloseTo(c.get("porcentaje").asDouble(), within(0.1));
            }
            soft.assertAll();
        }
    }

    // ================================================================== medidas descriptivas (secciones 6 y 7)
    @Test
    @DisplayName("Medidas descriptivas de años de vida profesional y tiempo desempleado")
    void medidasDescriptivas() {
        JsonNode d = datos("medidas.json");
        Map<String, DescriptiveStatistics.Summary> resumen = Map.of(
                "Años de vida profesional", DescriptiveStatistics.summarize(lista(d.get("aniosVidaProfesional")), 2),
                "Tiempo desempleado", DescriptiveStatistics.summarize(lista(d.get("tiempoDesempleado")), 2));
        SoftAssertions soft = new SoftAssertions();
        for (JsonNode check : d.get("comprobaciones")) {
            String[] partes = check.get("dato").asText().split(": ");
            DescriptiveStatistics.Summary s = resumen.get(partes[0]);
            Double actual = switch (partes[1]) {
                case "media" -> s.mean();
                case "mediana" -> s.median();
                case "desviación estándar" -> s.sampleStandardDeviation();
                default -> throw new IllegalArgumentException("Medida sin correspondencia: " + partes[1]);
            };
            comprobar(soft, "Medidas", check, actual);
        }
        soft.assertAll();
    }

    private static List<Double> lista(JsonNode arreglo) {
        List<Double> valores = new ArrayList<>();
        arreglo.forEach(v -> valores.add(v.asDouble()));
        return valores;
    }

    // ================================================================== análisis exploratorio (sección 10.6)
    @Nested
    @DisplayName("Análisis exploratorio: casos E1 y E2")
    class Exploratorio {

        private static final UUID DATASET = UUID.randomUUID();
        private final AnalyticsService analytics = mock(AnalyticsService.class);
        private final AnalisisExploratorioService servicio = new AnalisisExploratorioService(analytics);

        static Stream<Arguments> casos() {
            return elementos(datos("exploratorio.json").get("casos")).map(c -> Arguments.of(c.get("id").asText(), c));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("casos")
        void coincideCeldaPorCelda(String nombre, JsonNode caso) {
            String x = caso.get("x").asText(), y = caso.get("y").asText(), z = caso.get("z").asText();
            List<AnalyticsService.ExploratoryRow> registros = registros(caso);
            when(analytics.exploratoryRows(eq(DATASET), any(), eq(x), eq(y), eq(z)))
                    .thenReturn(new AnalyticsService.ExploratoryRows(DATASET, registros.size(), registros.size(), registros, Set.of(x, y, z)));

            ExploratoryDto dto = servicio.analizar(DATASET, TituladosFilter.none(), x, y, z);

            SoftAssertions soft = new SoftAssertions();
            soft.assertThat(dto.status()).as(nombre + " · estado del resultado").isEqualTo(ExploratoryDto.OK);
            for (JsonNode esperado : caso.get("celdas")) {
                String fila = esperado.get("fila").asText(), columna = esperado.get("columna").asText();
                Summary actual = dto.cells().stream().filter(c -> c.row().equals(fila) && c.column().equals(columna))
                        .map(ExploratoryDto.Cell::summary).findFirst().orElse(null);
                if (actual == null) {
                    soft.fail("%s · %s · %s: el sistema no devolvió la celda", nombre, fila, columna);
                    continue;
                }
                comparar(soft, nombre + " · " + fila + " · " + columna, esperado, actual);
            }
            comparar(soft, nombre + " · total (personas)", caso.get("total"), dto.global());
            soft.assertAll();
        }

        /** Registros del caso con las reglas del formulario: el área solo corresponde con interés; el financiamiento, con formación. */
        private static List<AnalyticsService.ExploratoryRow> registros(JsonNode caso) {
            boolean e2 = caso.get("x").asText().equals("area_posgrado_interes");
            JsonNode genero = caso.get("genero");
            List<AnalyticsService.ExploratoryRow> filas = new ArrayList<>();
            for (JsonNode r : datos("exploratorio.json").get("registros")) {
                if (genero != null && !genero.isNull() && !genero.asText().equals(r.get("genero").asText())) continue;
                String z = r.get("anios").isNull() ? null : String.valueOf(r.get("anios").asDouble());
                if (e2) {
                    filas.add(new AnalyticsService.ExploratoryRow(texto(r, "area"), "Sí".equals(texto(r, "interes")),
                            texto(r, "financiamiento"), "Sí".equals(texto(r, "formacion")), z, true, z));
                } else {
                    filas.add(new AnalyticsService.ExploratoryRow(texto(r, "situacion"), true, texto(r, "interes"), true, z, true, z));
                }
            }
            return filas;
        }

        private static String texto(JsonNode r, String campo) {
            return r.get(campo) == null || r.get(campo).isNull() ? null : r.get(campo).asText();
        }

        private static void comparar(SoftAssertions soft, String descripcion, JsonNode esperado, Summary actual) {
            soft.assertThat(actual.n()).as(descripcion + " · n").isEqualTo(esperado.get("n").asLong());
            soft.assertThat(actual.m()).as(descripcion + " · m").isEqualTo(esperado.get("m").asLong());
            comprobarMedida(soft, descripcion + " · cobertura", esperado.get("cobertura"), actual.coverage());
            comprobarMedida(soft, descripcion + " · media", esperado.get("media"), actual.mean());
            comprobarMedida(soft, descripcion + " · mediana", esperado.get("mediana"), actual.median());
            comprobarMedida(soft, descripcion + " · desviación estándar", esperado.get("desviacion"), actual.standardDeviation());
            comprobarMedida(soft, descripcion + " · mínimo", esperado.get("minimo"), actual.min());
            comprobarMedida(soft, descripcion + " · máximo", esperado.get("maximo"), actual.max());
            soft.assertThat(actual.state()).as(descripcion + " · estado").isEqualTo(esperado.get("estado").asText());
        }
    }
}
