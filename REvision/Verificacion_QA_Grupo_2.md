# SimulacionEM · Verificación del plan de QA del Grupo 2

**Resultado de la carga de prueba.** Los dos libros originales de `docs/datos-originales` producen 179 respuestas válidas de titulados y 77 de empleadores. Se usaron las primeras hojas, con la fila 1 como encabezado. La verificación se hizo en una base temporal. Los archivos originales y las cargas que ya estaban en el sistema permanecen intactos.

La referencia es el *Informe Actividad 4 — Plan de Mejoras para el Grupo 2*, páginas 62 a 69 y 110, y el defecto BUG-C4-06 de la página 53. El archivo de ponderación cuyo nombre comienza por `_$` contiene 165 bytes de información temporal de Office. No contiene las hojas de la rúbrica. Este informe no asigna una nueva calificación.

## 1. Integridad de la muestra · I2.5, I4.8 e I5.1

**Tabla 1. Respuestas procesadas por el importador**

| Encuesta | Base del informe anterior | Filas originales | Repetidas excluidas | Válidas | Errores de carga |
|---|---:|---:|---:|---:|---:|
| Titulados | 148 | 184 | 5 | 179 | 0 |
| Empleadores | 53 | 80 | 3 | 77 | 0 |

Fuente de las tablas 1 a 4 — Encuestas originales de titulados y empleadores procesadas por [PlanMejorasQaIT](../src/test/java/com/simulacionem/encuesta/application/service/PlanMejorasQaIT.java).

**Tabla 2. Trazabilidad sin datos de contacto**

| Encuesta | Filas excluidas | Fila conservada |
|---|---|---:|
| Titulados | 5 y 52 | 108 |
| Titulados | 30 | 32 |
| Titulados | 51 | 106 |
| Titulados | 71 | 72 |
| Empleadores | 18 y 20 | 32 |
| Empleadores | 23 | 37 |

El importador compara las respuestas válidas dentro de cada archivo. Conserva la más reciente según la marca temporal. Si las fechas empatan o faltan en todo el grupo, conserva la última fila. Una fecha válida tiene prioridad sobre una ausente. La pantalla de carga muestra las exclusiones dentro del total de rechazadas.

En titulados se compara la combinación disponible de correo y teléfono normalizados. Una coincidencia parcial con otro contacto distinto genera un aviso. En empleadores se compara la organización normalizada junto con el tamaño declarado. **Las filas 14 y 61 permanecen incluidas.** Tienen tamaños distintos y el anexo de QA no las identifica como duplicadas.

Las columnas de identificación se utilizan durante la comparación y quedan fuera del análisis. Una base previamente anonimizada puede carecer de claves para detectar repeticiones. Para obtener los totales de esta verificación se necesita procesar los originales con la versión corregida. El control de archivos ya importados continúa vigente.

## 2. Clasificación de años de vida profesional · I2.4

**Desglose común para la sección 4.2 y la Tabla 45.** De las 179 respuestas, 174 aportan una duración válida (97,21 %), 2 se consideran sin respuesta (filas 2 y 80, una vacía y otra con «N/A») y 3 contienen valores sin una duración numérica inequívoca (filas 127, 167 y 183). Una cota como «más de 10 años» no permite determinar una cantidad exacta. Se excluye únicamente la celda del cálculo numérico.

En E1, situación laboral e interés en posgrado, se clasificaron 179 personas. Las 174 duraciones válidas dan una media de **9,07 años** y una mediana de **6**. En E2, área de interés y financiamiento de la formación cursada, 101 personas responden ambas categorías y 99 aportan la duración. Su media es **8,99 años** y la mediana es **7**. Las 78 personas restantes quedan fuera de E2 por las ramas del cuestionario.

## 3. Cruces recalculados · I5.1 y BUG-C4-06

**Tabla 3. Pruebas principales por cruce, con α = 0,05**

| ID | Variables | n | Prueba y estadístico | p | Efecto |
|---|---|---:|---|---:|---:|
| C1 | Sector laboral × remuneración | 136 | Mann–Whitney U = 2426 | 0,000159 | r biserial = 0,4275 |
| C2 | Financiamiento × nivel de formación complementaria | 115 | Kruskal–Wallis H = 3,5556 | 0,164184 | ε² = 0,0312 |
| C3 | Formación complementaria × interés en posgrado | 179 | Pearson χ² = 2,9325 | 0,086813 | φ = 0,1280 |
| C4 | Situación laboral × interés en posgrado | 179 | Fisher–Freeman–Halton | 0,320068 | V = 0,1177 |
| C5 | Tipo de organización × contratación en los últimos 5 años | 77 | Fisher exacta | 0,146388 | φ = 0,1780 |
| C6 | Satisfacción × concordancia de la formación con los requerimientos | 178 | Spearman ρ = 0,5648 | < 0,000001 | ρ = 0,5648 |
| C7 | Situación laboral × satisfacción | 178 | Kruskal–Wallis H = 0,2375 | 0,888018 | ε² = 0,0013 |
| C8 | Satisfacción × pertinencia del trabajo respecto a la formación | 135 | Spearman ρ = 0,3698 | 0,000010 | ρ = 0,3698 |
| C9 | Contratación en los últimos 5 años × confianza en la carrera | 72 | Mann–Whitney U = 370 | 0,873437 | r biserial = 0,0278 |
| C10 | Rubro de la organización × remuneración | 136 | Kruskal–Wallis H = 22,7816 | 0,000300 | ε² = 0,1688 |

Cada cruce usa las respuestas aplicables con ambas variables disponibles. C5 y C9 corresponden a empleadores. Los demás corresponden a titulados. C2, C4 y C10 emplean 10 000 permutaciones o tablas simuladas. En C6 el valor p se redondea a cero con seis decimales, por lo que se informa mediante un límite.

En esta muestra hay diferencias de remuneración por sector y por rubro (C1 y C10). C10 por sí solo no identifica qué pares de rubros difieren. La satisfacción se relaciona positivamente con la concordancia y la pertinencia (C6 y C8). En los otros seis cruces la evidencia es insuficiente para afirmar una asociación al umbral indicado. Los resultados describen asociaciones sin establecer causalidad.

Las dos comprobaciones por edad de la Actividad 3 dieron ρ = 0,3530 para C6 entre 31 y 34 años (P1, n = 23, p = 0,181982) y U = 108 para C1 entre 27 y 30 años (P2, n = 26, p = 0,010899). Son subgrupos pequeños.

En los cruces aplicables de respuesta única se muestra también χ² de Pearson cuando la prueba principal es otra. Si alguna frecuencia esperada es inferior a 1 o más del 20 % son menores de 5, se omite el p asintótico de Pearson. La conclusión sigue la prueba principal.

## 4. Proyección y competencias · I3.11, I3.14 e I3.15

**Tabla 4. Previsión de incorporación de titulados**

| Respuesta | Organizaciones | Porcentaje |
|---|---:|---:|
| Depende del crecimiento o de nuevos proyectos | 44 | 57,14 % |
| Alta probabilidad de contratar | 22 | 28,57 % |
| Sin contratación prevista actualmente | 11 | 14,29 % |
| Total | 77 | 100,00 % |

La mayoría de las organizaciones condiciona la incorporación a su crecimiento. Solo 22 declaran una probabilidad alta. Estas respuestas miden intención y no permiten estimar el número de vacantes. El panel de empleadores actualiza la tabla y su lectura con los filtros.

Los dos Excel históricos carecen de la cuadrícula de competencias. La versión corregida admite ocho competencias técnicas y ocho transversales. Comunicación, trabajo en equipo, ética profesional y responsabilidad social aparecen por separado. La escala admite de 1 a 5 y en empleadores se distingue «No observado». Las pruebas sintéticas comprueban la importación. **Faltan respuestas reales a las cuadrículas para estimar las brechas**. No se asignaron valores a partir de opiniones generales.

## 5. Instrumentos y ramificación · I4.2, I4.6, I4.7 e I4.9

Las plantillas de [titulados](../form/form_export_titulados00.json) y [empleadores](../form/form_export_empleadores00.json) comienzan con la aceptación obligatoria. El importador descarta sin guardar las respuestas sin aceptación cuando existe la columna «Consentimiento informado». Las exportaciones históricas sin esa columna se procesan como tales, sin atribuirles consentimiento retroactivo. La confirmación de quien carga el archivo es independiente de la aceptación del encuestado.

**Anexo A.** El [diagrama de titulados](../form/form_flujo_titulados00.mermaid) muestra que la formación complementaria habilita sus preguntas y el interés en posgrado habilita las preferencias. La situación laboral deriva a trabajo en una organización, emprendimiento o desempleo. En las dos primeras ramas se consulta si es el primer empleo. En la tercera se pregunta si hubo trabajo previo. Una respuesta afirmativa lleva al bloque de primer trabajo y una negativa al cierre.

**Anexo B.** El [diagrama de empleadores](../form/form_flujo_empleadores00.mermaid) sigue la secuencia de datos generales, empleabilidad, formación y relación con la carrera. Ambas encuestas requieren aceptar el aviso para enviar la respuesta.

**Configuración en origen.** El archivo [ConfigurarQA.gs](../form/ConfigurarQA.gs) está preparado para ejecutarse como script vinculado a una copia sin publicar y sin respuestas de cada instrumento en Google Forms. La función `configurarQA` agrega el aviso, configura validaciones y completa las cuadrículas sin cambiar los saltos. Limita las duraciones a 0–100 años con hasta dos decimales, los años calendario a cuatro cifras hasta el año de ejecución y el teléfono a 7–15 dígitos. Valida también el formato del correo de contacto. El límite de año debe actualizarse al cambiar de gestión.

Se verificó localmente la configuración simulada de los dos instrumentos, incluida una segunda ejecución sin duplicar preguntas. Quedan pendientes la aplicación en Google Forms y las capturas de la aceptación, los rechazos de entradas inválidas y los saltos. El script no publica formularios. Referencias técnicas de Google para [formularios](https://developers.google.com/apps-script/reference/forms/form), [validación de texto](https://developers.google.com/apps-script/reference/forms/text-validation-builder) y [cuadrículas](https://developers.google.com/apps-script/reference/forms/grid-item).

## 6. Reproducción y alcance de la verificación

1. Usar PostgreSQL de pruebas vacío, con las variables `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD` apuntando a esa instancia. La ejecución verificada usó PostgreSQL 17.6 y las migraciones V1 a V9.
2. Con Node y las dependencias de `frontend` instaladas, colocar en `docs/datos-originales` un Excel de titulados y otro de empleadores identificados por esos términos en el nombre. Desde la raíz, ejecutar en PowerShell `.\mvnw.cmd -DskipFrontend "-Dtest=*Test,PlanMejorasQaIT" test`.
3. Consultar `target/qa-grupo2.json` para los resultados agregados. La prueba de los Excel revierte su transacción y comprueba las filas de la tabla 2. En `frontend`, ejecutar `npm run lint` y `npm run build`.

**Resultado de pruebas.** 140 aprobadas, ninguna fallida y 1 omitida por requerir los antiguos CSV privados de `data/`. La comprobación con los Excel originales sí se ejecutó. El frontend superó lint y compilación con un aviso de tamaño de paquetes.

**Evidencia pendiente.** C1 y C2 requieren fichas, constancias y comprobantes de campo. I2.7, I5.6 y C7 requieren edición y revisión de los informes académicos. Este documento aporta los cálculos y la metodología para esa revisión. Las constancias, la edición de los informes y la nueva puntuación de la rúbrica no se dan por cumplidas.
