// Para una copia de Google Forms vinculada al script, sin publicar y sin respuestas.
// No cambia los saltos entre secciones ni publica el formulario.
function configurarQA() {
  const form = FormApp.getActiveForm();
  if (!form || !form.supportsAdvancedResponderPermissions() || form.isPublished() || form.getResponses().length) {
    throw new Error('Se requiere una copia vinculada, sin publicar y sin respuestas.');
  }
  const normalizar = texto => texto.normalize('NFD').replace(/[\u0300-\u036f]/g, '')
    .toLowerCase().replace(/\s+/g, ' ').trim();
  const textos = form.getItems(FormApp.ItemType.TEXT).map(item => item.asTextItem());
  const titulados = textos.some(item => normalizar(item.getTitle()).includes('anos de vida profesional'));
  const empleadores = textos.some(item => normalizar(item.getTitle()).includes('nombre de la empresa o institucion'));
  if (titulados === empleadores) throw new Error('No se identificó un único instrumento del Grupo 2.');

  const aviso = form.getItems().find(item => normalizar(item.getTitle()) === 'consentimiento informado');
  const consentimiento = aviso ? aviso.asCheckboxItem() : form.addCheckboxItem();
  consentimiento.setTitle('Consentimiento informado')
    .setHelpText('La participación es voluntaria. La Carrera de Ingeniería de Sistemas usará las respuestas para la autoevaluación académica y el análisis de empleabilidad. Los datos de contacto e identificación permiten comprobar respuestas repetidas. Los resultados se presentarán de forma agregada, sin divulgar esos datos. Si no acepta este uso, cierre el formulario sin enviarlo.')
    .setChoiceValues(['Acepto']).showOtherOption(false).setRequired(true);
  if (consentimiento.getIndex() !== 0) form.moveItem(consentimiento, 0);

  const anio = new Date().getFullYear();
  const permitidos = Array.from({length: anio - 1999}, (_, i) => 2000 + i);
  for (const item of textos) {
    const titulo = normalizar(item.getTitle());
    const regla = FormApp.createTextValidation();
    if (titulo.includes('anos de vida profesional') || titulo.includes('cantidad corresponde al total de tiempo')) {
      regla.requireTextMatchesPattern('^(100([.,]0{1,2})?|[0-9]{1,2}([.,][0-9]{1,2})?)$')
        .setHelpText('Escriba de 0 a 100 años, con hasta dos decimales y sin texto ni espacios.');
    } else if (titulo === 'ano de titulacion' || titulo === 'ano de inicio de operaciones') {
      regla.requireTextMatchesPattern('^(1[0-9]{3}|' + permitidos.join('|') + ')$')
        .setHelpText('Escriba cuatro dígitos hasta el año ' + anio + '.');
    } else if (titulo.includes('numero telefonico de contacto') || titulo === 'whatsapp business') {
      regla.requireTextMatchesPattern('^[+]?([0-9] ?){6,14}[0-9]$')
        .setHelpText('Escriba entre 7 y 15 dígitos. Puede incluir el prefijo internacional.');
    } else if (titulo === 'email de contacto') {
      regla.requireTextIsEmail().setHelpText('Escriba un correo electrónico válido.');
    } else continue;
    item.setValidation(regla.build());
  }

  const columnas = ['1 - Muy insuficiente', '2 - Insuficiente', '3 - Aceptable',
    '4 - Suficiente', '5 - Muy suficiente'];
  if (empleadores) columnas.push('No observado');
  const grupos = [
    ['TÉCNICAS (hard skills)', ['Programación y desarrollo de software', 'Bases de datos',
      'Redes e infraestructura', 'Seguridad informática', 'Análisis de datos',
      'Ingeniería de requisitos y modelado de sistemas', 'Gestión de proyectos', 'Cloud / DevOps']],
    ['TRANSVERSALES (soft skills)', ['Comunicación oral y escrita', 'Trabajo en equipo',
      'Resolución de problemas', 'Liderazgo', 'Inglés técnico', 'Aprendizaje autónomo',
      'Ética profesional', 'Responsabilidad social']]
  ];
  const cierre = titulados ? ': ¿Qué tan preparado lo dejó la Carrera?' : ' que demuestran los titulados';
  const grillas = form.getItems(FormApp.ItemType.GRID).map(item => item.asGridItem());
  for (const [grupo, filas] of grupos) {
    const prefijo = 'Competencias ' + grupo;
    const actual = grillas.find(item => normalizar(item.getTitle()).startsWith(normalizar(prefijo.split(' (')[0])));
    if (actual) {
      const previas = actual.getRows();
      const faltantes = filas.filter(fila => !previas.map(normalizar).includes(normalizar(fila)));
      if (faltantes.length) actual.setRows(previas.concat(faltantes));
    } else {
      form.addGridItem().setTitle(prefijo + cierre).setRows(filas).setColumns(columnas).setRequired(true);
    }
  }
}
