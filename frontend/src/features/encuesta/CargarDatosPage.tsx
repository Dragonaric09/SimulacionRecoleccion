import { useEffect, useRef, useState } from "react";
import {
  AlertTriangle,
  CheckCircle2,
  FileSpreadsheet,
  FileUp,
  Pencil,
  RefreshCw,
  Trash2,
  UploadCloud,
} from "lucide-react";
import {
  Attachment,
  AttachmentAction,
  AttachmentActions,
  AttachmentContent,
  AttachmentDescription,
  AttachmentMedia,
  AttachmentTitle,
} from "@/components/ui/attachment";
import { Button } from "@/components/ui/button";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { StatusPanel } from "@/components/analytics/StatusPanel";
import { Badge } from "@/components/analytics/Badge";
import { useDatasetContext } from "@/app/DatasetContext";
import { toUploadableFile } from "./workbookCsv";
import {
  deleteDataset,
  importDataset,
  listDatasetIssues,
  listDatasets,
  renameDataset,
  validateDataset,
  type DatasetSummary,
  type Issue,
  type ImportReport,
} from "./api";
import {
  Popover,
  PopoverContent,
  PopoverDescription,
  PopoverHeader,
  PopoverTitle,
  PopoverTrigger,
} from "@/components/ui/popover";

type SurveyType = "TITULADOS" | "EMPLEADORES";

export function CargarDatosPage() {
  const { activeIds, refreshDatasets, setActiveDataset } = useDatasetContext();
  const [surveyType, setSurveyType] = useState<SurveyType>("TITULADOS");
  const [authorized, setAuthorized] = useState(false);
  const [file, setFile] = useState<File | null>(null);
  const [report, setReport] = useState<ImportReport | null>(null);
  const [datasets, setDatasets] = useState<DatasetSummary[]>([]);
  const [loading, setLoading] = useState<"validate" | "import" | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [datasetToDelete, setDatasetToDelete] = useState<DatasetSummary | null>(null);
  const [error, setError] = useState<string | null>(null);
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    listDatasets()
      .then(setDatasets)
      .catch(() => undefined);
  }, []);

  async function chooseFile(selected: File | null) {
    setFile(null);
    if (inputRef.current) inputRef.current.value = "";
    setReport(null);
    setError(null);
    if (!selected || !authorized || loading) return;
    setLoading("validate");
    try {
      const next = await toUploadableFile(selected);
      setFile(next);
      const nextReport = await validateDataset(next);
      setReport(nextReport);
      if (nextReport.surveyType === "TITULADOS" || nextReport.surveyType === "EMPLEADORES") {
        setSurveyType(nextReport.surveyType);
      }
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : String(cause));
    } finally {
      setLoading(null);
    }
  }

  async function process() {
    if (!authorized || !file || !report || report.datasetId || report.rowsValid === 0) return;
    setLoading("import");
    setError(null);
    try {
      const imported = await importDataset(file);
      setReport(imported);
      const nextDatasets = await listDatasets();
      setDatasets(nextDatasets);
      if (imported.datasetId)
        setActiveDataset(imported.surveyType as SurveyType, imported.datasetId);
      refreshDatasets();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : String(cause));
    } finally {
      setLoading(null);
    }
  }

  async function removeDataset(dataset: DatasetSummary) {
    setDeletingId(dataset.id);
    setError(null);
    try {
      await deleteDataset(dataset.id);
      setDatasets((current) =>
        current.filter((item) => item.id !== dataset.id),
      );
      if (activeIds[dataset.surveyType as SurveyType] === dataset.id)
        setActiveDataset(dataset.surveyType as SurveyType, undefined);
      refreshDatasets();
      if (report?.datasetId === dataset.id) setReport(null);
      setDatasetToDelete(null);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : String(cause));
    } finally {
      setDeletingId(null);
    }
  }

  async function rename(dataset: DatasetSummary) {
    const name = window.prompt("Nombre visible del dataset", dataset.displayName ?? dataset.sourceFileName);
    if (name === null || !name.trim()) return;
    try {
      const updated = await renameDataset(dataset.id, name);
      setDatasets((current) => current.map((item) => item.id === updated.id ? updated : item));
      refreshDatasets();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : String(cause));
    }
  }

  function requestRemoveDataset(dataset: DatasetSummary) {
    setDatasetToDelete(dataset);
  }

  const surveyLabel = surveyType === "TITULADOS" ? "Titulados" : "Empleadores";
  const surveyAccent = surveyType === "TITULADOS"
    ? {
        text: "text-titulados",
        borderHover: "hover:border-titulados",
        backgroundHover: "hover:bg-titulados/5",
      }
    : {
        text: "text-empleadores",
        borderHover: "hover:border-empleadores",
        backgroundHover: "hover:bg-empleadores/5",
      };
  const visibleDatasets = datasets.filter((dataset) => dataset.surveyType === surveyType);
  const canProcess = Boolean(
    authorized &&
    file &&
    report &&
    !report.datasetId &&
    report.rowsValid > 0 &&
    report.surveyType === surveyType,
  );

  return (
    <div className="mx-auto w-full max-w-7xl space-y-6">
      <div className="flex flex-col justify-between gap-4 pt-1 md:flex-row md:items-end">
        <div>
          <h1 className="headline-page tracking-tight">Cargar datos</h1>
          <p className="mt-1 max-w-3xl text-sm text-ink-600">
            Importa el archivo de respuestas (.csv o .xlsx) para validar su
            estructura y preparar el dataset para el análisis cuantitativo.
          </p>
        </div>
      </div>

      <div className="space-y-2">
        <div className="inline-flex rounded-lg border border-border-line bg-surface-container-low p-1">
        {(["TITULADOS", "EMPLEADORES"] as SurveyType[]).map((type) => (
          <button
            key={type}
            type="button"
            onClick={() => setSurveyType(type)}
            className={`rounded-md px-5 py-2 text-sm font-medium transition-colors ${surveyType === type ? "bg-surface-white text-ink-900 shadow-sm" : "text-ink-600 hover:text-ink-900"}`}
          >
            {type === "TITULADOS" ? "Titulados" : "Empleadores"}
          </button>
        ))}
        </div>
        <p className="text-sm text-ink-600">Selecciona el tipo de encuesta para cargar un archivo y ver sus archivos importados.</p>
      </div>

      <Card className="overflow-hidden rounded-xl border-0 shadow-sm">
        <CardHeader>
          <CardTitle className="flex items-center gap-2 title-card">
            <UploadCloud className={`size-5 ${surveyAccent.text}`} />
            Archivo de respuestas
          </CardTitle>
          <CardDescription>Archivo CSV (UTF-8) o Excel (.xlsx) exportado desde Google Forms o Microsoft Forms</CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="space-y-2 rounded-lg border border-border-line bg-surface-container-low p-4 text-sm text-ink-700">
            <h2 className="font-semibold text-ink-900">Privacidad de las respuestas</h2>
            <p>
              El archivo se envía al servidor al seleccionarlo. Se usan los contactos de titulados y los
              nombres de las organizaciones para detectar duplicados dentro del archivo. Esas columnas
              se excluyen del análisis. Retira los datos personales de las respuestas abiertas antes de cargarlo.
            </p>
            <label className="flex items-start gap-2 font-medium">
              <input
                type="checkbox"
                className="mt-1"
                checked={authorized}
                disabled={loading !== null}
                onChange={(event) => {
                  setAuthorized(event.target.checked);
                  if (!event.target.checked) void chooseFile(null);
                }}
              />
              Confirmo que tengo autorización para procesar estas respuestas con fines académicos.
            </label>
          </div>
          <input
            disabled={!authorized || loading !== null}
            ref={inputRef}
            type="file"
            accept=".csv,.xlsx,text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            className="sr-only"
            onChange={(event) => chooseFile(event.target.files?.[0] ?? null)}
          />
          <button
            type="button"
            disabled={!authorized || loading !== null}
            onClick={() => inputRef.current?.click()}
            className={`group flex w-full flex-col items-center justify-center gap-2 rounded-xl border-2 border-dashed border-border-line bg-surface-container-low p-10 text-center transition-colors ${surveyAccent.borderHover} ${surveyAccent.backgroundHover}`}
          >
            <span className={`flex size-12 items-center justify-center rounded-lg bg-surface-white shadow-sm ${surveyAccent.text}`}>
              <FileUp className="size-7 transition-transform group-hover:-translate-y-0.5" />
            </span>
            <span className="font-medium text-ink-900">
              {!authorized ? "Confirma la autorización para seleccionar el archivo" : loading === "validate" ? "Validando archivo…" : "Seleccionar archivo"}
            </span>
            <span className="text-xs text-ink-600">
              {file
                ? file.name
                : `Archivo de ${surveyLabel.toLowerCase()}`}
            </span>
          </button>
          {file && (
            <Attachment className="w-full border-border-line bg-white">
              <AttachmentMedia>
                <FileSpreadsheet className={surveyAccent.text} />
              </AttachmentMedia>
              <AttachmentContent>
                <AttachmentTitle>{file.name}</AttachmentTitle>
                <AttachmentDescription>
                  {(file.size / 1024).toFixed(1)} KB · Archivo CSV seleccionado
                </AttachmentDescription>
              </AttachmentContent>
              <AttachmentActions>
                <AttachmentAction disabled={loading !== null} variant="outline" size="sm" onClick={() => chooseFile(null)}>
                  Quitar archivo
                </AttachmentAction>
              </AttachmentActions>
            </Attachment>
          )}
          <div className="flex flex-wrap gap-2">
            <Button
              variant="secondary"
              onClick={process}
              disabled={!canProcess || loading !== null}
            >
              {loading === "import" ? (
                <>
                  <RefreshCw className="animate-spin" />
                  Procesando…
                </>
              ) : (
                "Importar"
              )}
            </Button>
          </div>
        </CardContent>
      </Card>

      {error && (
        <StatusPanel
          kind="warning"
          title="No se pudo completar la operación"
          description={error}
        />
      )}
      {report && <ImportReportView report={report} expectedType={surveyType} />}
      <DatasetList
        datasets={visibleDatasets}
        activeId={activeIds[surveyType]}
        onUse={(dataset) => setActiveDataset(surveyType, dataset.id)}
        deletingId={deletingId}
        onDelete={requestRemoveDataset}
        onRename={rename}
      />
      <AlertDialog
        open={datasetToDelete !== null}
        onOpenChange={(open) => !open && setDatasetToDelete(null)}
      >
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>¿Eliminar este dataset?</AlertDialogTitle>
            <AlertDialogDescription>
              {datasetToDelete && (
                <>
                  Se eliminará <strong>{datasetToDelete.sourceFileName}</strong> junto con sus respuestas e incidencias. Esta acción no se puede deshacer.
                </>
              )}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              variant="destructive"
              onClick={() => datasetToDelete && void removeDataset(datasetToDelete)}
            >
              Eliminar dataset
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  );
}

function ImportReportView({
  report,
  expectedType,
}: {
  report: ImportReport;
  expectedType: SurveyType;
}) {
  const typeMismatch = report.surveyType !== expectedType;
  // Las preguntas ausentes se muestran aparte, como aviso destacado; el resto queda en la lista de incidencias.
  const missingQuestions = report.issues.filter((issue) => issue.code === "PREGUNTA_AUSENTE");
  const incompleteFormat = report.issues.some((issue) => issue.code === "FORMATO_INCOMPLETO");
  const groupedIssues = groupIssues(
    report.issues.filter((issue) => issue.code !== "PREGUNTA_AUSENTE" && issue.code !== "FORMATO_INCOMPLETO"),
  );
  return (
    <Card className="rounded-xl border-0 shadow-sm">
      <CardHeader>
        <CardTitle className="flex items-center gap-2 title-card">
          {report.errors === 0 ? (
            <CheckCircle2 className="text-status-success" />
          ) : (
            <AlertTriangle className="text-status-warning" />
          )}
          Resultado de validación
        </CardTitle>
        <CardDescription>
          {typeMismatch
              ? `Este archivo parece de ${formatSurveyType(report.surveyType).toLowerCase()}. Seleccionaste ${formatSurveyType(expectedType).toLowerCase()}.`
              : `Tipo detectado: ${formatSurveyType(report.surveyType)}`}
        </CardDescription>
      </CardHeader>
      <CardContent className="space-y-4">
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
          {[
            ["Leídas", report.rowsRead],
            ["Válidas", report.rowsValid],
            ["Rechazadas", report.rowsRejected],
            ["Avisos", report.warnings],
          ].map(([label, value]) => (
            <div
              key={String(label)}
              className="rounded-lg bg-surface-container-low p-3"
            >
              <p className="caption-meta uppercase tracking-wider text-ink-600">
                {label}
              </p>
              <p className="display-kpi tabular-nums text-ink-900">{value}</p>
            </div>
          ))}
        </div>
        {report.duplicates > 0 && (
          <StatusPanel
            kind="warning"
            title={`Respuestas duplicadas excluidas · ${report.duplicates}`}
            description="Ya están incluidas en las filas rechazadas. Se conserva la respuesta válida más reciente de cada grupo. En empates se usa la última fila. Revisa las incidencias antes de importar."
          />
        )}
        {incompleteFormat && (
          <StatusPanel
            kind="warning"
            title="Formato inconsistente con el instrumento"
            description={`El archivo no trae ${missingQuestions.length === 1 ? "una pregunta" : `${missingQuestions.length} preguntas`} del formulario. Se importó lo disponible, pero algunas secciones o gráficas no mostrarán información:`}
          >
            <ul className="mt-2 list-disc space-y-1 pl-5 text-sm">
              {missingQuestions.map((issue) => (
                <li key={issue.message}>{issue.message}</li>
              ))}
            </ul>
          </StatusPanel>
        )}
        {groupedIssues.length > 0 && (
          <div className="space-y-2">
            <p className="label-default text-ink-600">Incidencias detectadas</p>
            <div className="scrollbar-sidebar max-h-64 space-y-2 overflow-y-auto">
              {groupedIssues.map((issue) => (
                <div
                  key={`${issue.severity}-${issue.code}-${issue.message}`}
                  className={`rounded-lg border p-3 text-sm ${issue.severity === "ERROR" ? "border-red-200 bg-red-50 text-red-900" : "border-amber-200 bg-amber-50 text-amber-900"}`}
                >
                  <p className="font-medium">
                    {formatIssueSeverity(issue.severity)} · {formatIssueCode(issue.code)}
                    {issue.count > 1 ? ` · ${issue.count} casos` : ""}
                  </p>
                  <p>{issue.message}</p>
                </div>
              ))}
            </div>
          </div>
        )}
        {report.datasetId && (
          <StatusPanel
            kind="success"
            title="Dataset disponible"
            description={`Identificador: ${report.datasetId}`}
          />
        )}
      </CardContent>
    </Card>
  );
}

function groupIssues(issues: ImportReport["issues"]) {
  const groups = new Map<
    string,
    { severity: string; code: string; message: string; count: number }
  >();
  issues.forEach((issue) => {
    const key = `${issue.severity}|${issue.code}|${issue.message}`;
    const current = groups.get(key);
    if (current) current.count += 1;
    else
      groups.set(key, {
        severity: issue.severity,
        code: issue.code,
        message: issue.message,
        count: 1,
      });
  });
  return [...groups.values()];
}

function DatasetList({
  datasets,
  activeId,
  onUse,
  deletingId,
  onDelete,
  onRename,
}: {
  datasets: DatasetSummary[];
  activeId?: string;
  onUse: (dataset: DatasetSummary) => void;
  deletingId: string | null;
  onDelete: (dataset: DatasetSummary) => void;
  onRename: (dataset: DatasetSummary) => void;
}) {
  return (
    <Card className="rounded-xl border-0 shadow-sm">
      <CardHeader>
        <CardTitle className="title-card">Archivos cargados</CardTitle>
        <CardDescription>
          {datasets.length
            ? "El archivo marcado como En uso alimenta las pantallas de análisis."
            : "Todavía no hay archivos cargados de este tipo de encuesta."}
        </CardDescription>
      </CardHeader>
      <CardContent>
        {datasets.length > 0 && (
          <div className="space-y-2">
            {datasets
              .slice()
              .reverse()
              .map((dataset) => (
                <div
                  key={dataset.id}
                  className="flex items-center gap-3 rounded-lg border border-border-line bg-surface-white p-3 transition-colors hover:bg-surface-container-low"
                >
                  <button
                    type="button"
                    className="flex min-w-0 flex-1 items-center gap-3 text-left"
                    onClick={() => onUse(dataset)}
                  >
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-sm font-medium">
                        {dataset.displayName ?? dataset.sourceFileName}
                      </span>
                      <span className="block text-xs text-ink-600">
                        {formatSurveyType(dataset.surveyType)} · {dataset.rowsValid} respuestas válidas · {formatDatasetDate(dataset.importedAt)}
                      </span>
                    </span>
                    {activeId === dataset.id && <Badge tone="success">En uso</Badge>}
                  </button>
                  {dataset.warnings > 0 && (
                    <DatasetWarningsPopover dataset={dataset} />
                  )}
                  <Button variant="outline" size="sm" onClick={() => onRename(dataset)} aria-label={`Renombrar ${dataset.displayName ?? dataset.sourceFileName}`}>
                    <Pencil />
                    Renombrar
                  </Button>
                  <Button
                    variant="destructive"
                    size="sm"
                    onClick={() => onDelete(dataset)}
                    disabled={deletingId !== null}
                    aria-label={`Eliminar ${dataset.sourceFileName}`}
                  >
                    <Trash2 />
                    {deletingId === dataset.id ? "Eliminando…" : "Eliminar"}
                  </Button>
                </div>
              ))}
          </div>
        )}
      </CardContent>
    </Card>
  );
}

function DatasetWarningsPopover({ dataset }: { dataset: DatasetSummary }) {
  const [open, setOpen] = useState(false);
  const [issues, setIssues] = useState<Issue[] | null>(null);
  const [loading, setLoading] = useState(false);
  const groupedIssues = issues === null ? null : groupIssues(issues);

  useEffect(() => {
    if (!open || issues !== null) return;
    setLoading(true);
    listDatasetIssues(dataset.id)
      .then(setIssues)
      .catch(() => setIssues([]))
      .finally(() => setLoading(false));
  }, [dataset.id, issues, open]);

  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>
        <button type="button" className="text-xs font-medium text-amber-700 underline underline-offset-2">
          Con advertencias ({dataset.warnings})
        </button>
      </PopoverTrigger>
      <PopoverContent align="end" className="max-h-80 overflow-y-auto">
        <PopoverHeader>
          <PopoverTitle>Advertencias del archivo</PopoverTitle>
          <PopoverDescription>
            {dataset.warnings} caso{dataset.warnings === 1 ? "" : "s"} en {groupedIssues?.length ?? "…"} tipo{groupedIssues?.length === 1 ? "" : "s"} de advertencia.
          </PopoverDescription>
        </PopoverHeader>
        {loading && <p className="text-xs text-ink-600">Cargando detalle…</p>}
        {!loading && issues?.length === 0 && (
          <p className="text-xs text-ink-600">No se pudo recuperar el detalle de las incidencias.</p>
        )}
        {!loading && groupedIssues && groupedIssues.length > 0 && (
          <div className="space-y-2">
            {groupedIssues.map((issue) => (
              <div key={`${issue.severity}-${issue.code}-${issue.message}`} className="rounded-md border border-amber-200 bg-amber-50 p-2 text-xs text-amber-950">
                <p className="font-medium">
                  {formatIssueSeverity(issue.severity)} · {formatIssueCode(issue.code)}
                  {issue.count > 1 ? ` · ${issue.count} casos` : ""}
                </p>
                <p>{issue.message}</p>
              </div>
            ))}
          </div>
        )}
      </PopoverContent>
    </Popover>
  );
}

function formatDatasetDate(value?: string) {
  return value
    ? new Intl.DateTimeFormat("es-BO", { day: "numeric", month: "short", year: "numeric" }).format(new Date(value))
    : "Fecha no disponible";
}

function formatSurveyType(value: string) {
  const labels: Record<string, string> = {
    TITULADOS: "Titulados",
    EMPLEADORES: "Empleadores",
  };
  return labels[value] ?? formatTechnicalLabel(value);
}

function formatIssueSeverity(value: string) {
  const labels: Record<string, string> = {
    ERROR: "Error",
    ADVERTENCIA: "Advertencia",
    WARNING: "Advertencia",
  };
  return labels[value] ?? formatTechnicalLabel(value);
}

function formatIssueCode(value: string) {
  const labels: Record<string, string> = {
    TIPO_NO_RECONOCIDO: "Tipo no reconocido",
    COLUMNA_SIN_NOMBRE: "Columna sin nombre",
    ENCABEZADO_DUPLICADO: "Encabezado duplicado",
    RESPUESTA_DUPLICADA: "Respuesta duplicada",
    SIN_CONSENTIMIENTO: "Sin consentimiento",
    CONTACTO_COMPARTIDO: "Posible duplicado",
    SIN_CLAVE_DUPLICADOS: "Sin identificadores para comparar",
    FILA_DESALINEADA: "Fila desalineada",
    FECHA_NO_RECONOCIDA: "Fecha no reconocida",
    NUMERO_NO_RECONOCIDO: "Número no reconocido",
    FORMATO_INCOMPLETO: "Formato incompleto",
    PREGUNTA_AUSENTE: "Pregunta ausente en el archivo",
    PERFIL_INCOMPLETO: "Perfil de la organización incompleto",
    COMPETENCIAS_VACIAS: "Competencias sin respuesta",
    RESPUESTA_INCOMPLETA: "Fila sin respuestas analizables",
    COLUMNAS_DESCARTADAS: "Columnas descartadas",
    COLUMNA_DESCARTADA_CON_TEXTO: "Columna descartada con texto",
    COLUMNA_SIN_RESPUESTAS: "Pregunta sin respuestas",
    INSTRUMENTO_NO_RECONOCIDO: "Archivo que no corresponde al instrumento",
    VALOR_FUERA_DE_ESCALA: "Valor fuera de la escala",
  };
  return labels[value] ?? formatTechnicalLabel(value);
}

function formatTechnicalLabel(value: string) {
  return value
    .toLocaleLowerCase("es")
    .replace(/[_-]+/g, " ")
    .replace(/\b\w/g, (letter) => letter.toLocaleUpperCase("es"));
}
