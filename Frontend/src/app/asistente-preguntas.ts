export type RolAsistente = 'ADMIN' | 'MEDICO';
export type TemaAsistente = {
  pregunta: string;
  palabras: string[];
  respuesta: string;
  ruta: string;
  enlace: string;
  roles: RolAsistente[];
};

const AMBOS: RolAsistente[] = ['ADMIN', 'MEDICO'];
const MEDICO: RolAsistente[] = ['MEDICO'];
const ADMIN: RolAsistente[] = ['ADMIN'];

export const TEMAS_ASISTENTE: TemaAsistente[] = [
  { pregunta: '¿Cómo registro un trabajador?', palabras: ['registrar trabajador', 'registro de trabajador', 'crear trabajador', 'agregar trabajador', 'nuevo trabajador', 'trabajador'], respuesta: 'En Trabajadores pulsa Registrar trabajador, completa los datos obligatorios, selecciona una empresa activa y guarda el formulario.', ruta: '/trabajadores', enlace: 'Ir a trabajadores', roles: AMBOS },
  { pregunta: '¿Cómo busco un trabajador?', palabras: ['buscar trabajador', 'busco trabajador', 'buscar por apellido', 'buscar por documento', 'encontrar trabajador'], respuesta: 'En Trabajadores escribe el apellido o documento. También puedes filtrar por empresa y estado.', ruta: '/trabajadores', enlace: 'Ir a trabajadores', roles: AMBOS },
  { pregunta: '¿Cómo veo la ficha de un trabajador?', palabras: ['ficha de trabajador', 'ficha del trabajador', 'ver ficha', 'datos del trabajador'], respuesta: 'En el listado de Trabajadores localiza a la persona y pulsa Ver ficha para consultar sus datos.', ruta: '/trabajadores', enlace: 'Ir a trabajadores', roles: AMBOS },
  { pregunta: '¿Cómo selecciono la empresa de un trabajador?', palabras: ['seleccionar empresa', 'selecciono la empresa', 'empresa del trabajador', 'buscar empresa del trabajador', 'empresa de un trabajador'], respuesta: 'En el formulario del trabajador busca la empresa por razón social o RUC y selecciónala. Para un nuevo trabajador se muestran empresas activas.', ruta: '/trabajadores', enlace: 'Ir a trabajadores', roles: AMBOS },
  { pregunta: '¿Cómo edito un trabajador?', palabras: ['editar trabajador', 'edito un trabajador', 'modificar trabajador', 'actualizar trabajador'], respuesta: 'Como administrador, localiza al trabajador en el listado, pulsa Editar, modifica los datos y guarda los cambios.', ruta: '/trabajadores', enlace: 'Ir a trabajadores', roles: ADMIN },
  { pregunta: '¿Cómo registro una evaluación de IMC?', palabras: ['registrar imc', 'registro una evaluacion de imc', 'registrar evaluacion imc', 'nueva evaluacion imc', 'evaluar imc', 'imc'], respuesta: 'En Evaluación IMC selecciona al trabajador, ingresa su peso y talla y pulsa Guardar evaluación. El resultado guardado aparece en el panel.', ruta: '/imc', enlace: 'Ir a evaluación IMC', roles: MEDICO },
  { pregunta: '¿Cómo calcula el sistema el IMC?', palabras: ['calcula el sistema el imc', 'calcular imc', 'calcula imc', 'calculo el imc', 'calcular el imc', 'formula del imc', 'como se calcula el imc'], respuesta: 'El sistema divide el peso en kilogramos entre la talla en metros elevada al cuadrado y muestra el valor calculado y su clasificación.', ruta: '/imc', enlace: 'Ir a evaluación IMC', roles: MEDICO },
  { pregunta: '¿Qué peso y talla admite la evaluación?', palabras: ['peso y talla admite', 'rango de peso', 'rango de talla', 'valores de peso', 'medidas validas'], respuesta: 'El formulario de IMC admite un peso de 30 a 300 kg y una talla de 1 a 2,50 m, con hasta dos decimales.', ruta: '/imc', enlace: 'Ir a evaluación IMC', roles: MEDICO },
  { pregunta: '¿Cómo busco una evaluación reciente de IMC?', palabras: ['buscar evaluacion reciente de imc', 'busco una evaluacion reciente de imc', 'buscar imc', 'evaluaciones recientes de imc'], respuesta: 'En Evaluación IMC usa la búsqueda y los filtros de Evaluaciones recientes. Para una evaluación anterior, ingresa su número y pulsa Buscar.', ruta: '/imc', enlace: 'Ir a evaluación IMC', roles: MEDICO },
  { pregunta: '¿Cómo registro una prueba de salto?', palabras: ['registrar salto', 'registro una prueba de salto', 'registrar prueba de salto', 'nueva prueba de salto', 'salto'], respuesta: 'En Salto vertical selecciona al trabajador e ingresa su masa corporal y los alcances de pie y en salto. Luego pulsa Guardar prueba.', ruta: '/salto', enlace: 'Ir a salto vertical', roles: MEDICO },
  { pregunta: '¿Cómo se calcula la altura del salto?', palabras: ['calcular altura del salto', 'calcula la altura del salto', 'calculo de salto', 'formula de salto', 'altura del salto'], respuesta: 'El sistema obtiene la altura restando el alcance de pie al alcance en salto, ambos medidos en centímetros.', ruta: '/salto', enlace: 'Ir a salto vertical', roles: MEDICO },
  { pregunta: '¿Qué muestra la potencia del salto?', palabras: ['potencia del salto', 'potencia pico', 'potencia estimada', 'indicador de rendimiento'], respuesta: 'El resultado muestra la potencia pico estimada en vatios y su valor relativo en W/kg. La aplicación calcula el indicador a partir de la altura y la masa corporal.', ruta: '/salto', enlace: 'Ir a salto vertical', roles: MEDICO },
  { pregunta: '¿Cómo consulto el historial de un trabajador?', palabras: ['historial de un trabajador', 'historial del trabajador', 'consultar historial', 'consulto el historial', 'ver historial', 'historial', 'dashboard'], respuesta: 'En Dashboard e historial selecciona un trabajador y el tipo de evaluación. También puedes ajustar el periodo para consultar sus registros.', ruta: '/historial', enlace: 'Ir al dashboard', roles: MEDICO },
  { pregunta: '¿Cómo filtro evaluaciones por empresa y fecha?', palabras: ['filtrar por empresa', 'evaluaciones por empresa', 'filtro evaluaciones por empresa', 'resultados por empresa', 'filtro por fecha'], respuesta: 'En Dashboard e historial selecciona la empresa, el tipo de evaluación y el periodo. Puedes usar fechas personalizadas para acotar la consulta.', ruta: '/historial', enlace: 'Ir al dashboard', roles: MEDICO },
  { pregunta: '¿Cómo veo o descargo un resultado en PDF?', palabras: ['descargar pdf', 'descargo un resultado en pdf', 'ver pdf', 'resultado en pdf', 'abrir pdf', 'imprimir resultado'], respuesta: 'En una evaluación guardada pulsa Abrir resultado en PDF. También puedes abrir una evaluación desde el historial y elegir Ver en PDF; el visor permite descargarla o imprimirla.', ruta: '/historial', enlace: 'Ir al historial', roles: MEDICO },
  { pregunta: '¿Cómo envío un resultado por correo?', palabras: ['enviar correo', 'envio un resultado por correo', 'enviar resultado por correo', 'envio de resultados', 'mandar correo', 'correo', 'email'], respuesta: 'En el resultado guardado revisa el estado del correo. Si está disponible, pulsa Enviar por correo, comprueba el destinatario y confirma el envío.', ruta: '/historial', enlace: 'Ir al historial', roles: MEDICO },
  { pregunta: '¿Por qué no se envió el correo?', palabras: ['no se envio el correo', 'fallo correo', 'correo fallido', 'error al enviar correo', 'correo no enviado'], respuesta: 'Revisa el mensaje de estado de la evaluación, la dirección del destinatario y la configuración del servicio de correo. Si el envío quedó por verificar, revisa su estado antes de intentar de nuevo.', ruta: '/historial', enlace: 'Ir al historial', roles: MEDICO },
  { pregunta: '¿Cómo creo una empresa?', palabras: ['crear empresa', 'creo una empresa', 'registrar empresa', 'nueva empresa', 'empresa'], respuesta: 'Como administrador, abre Empresas, pulsa Crear empresa y completa la razón social y el RUC. Revisa el estado y guarda.', ruta: '/empresas', enlace: 'Ir a empresas', roles: ADMIN },
  { pregunta: '¿Cómo activo o desactivo una empresa?', palabras: ['activar empresa', 'desactivar empresa', 'activo o desactivo una empresa', 'empresa inactiva', 'estado de empresa'], respuesta: 'En Empresas localiza la empresa y pulsa Editar. Cambia su estado y guarda. Una empresa inactiva no se ofrece para nuevos trabajadores.', ruta: '/empresas', enlace: 'Ir a empresas', roles: ADMIN },
  { pregunta: '¿Cómo creo un usuario?', palabras: ['crear usuario', 'creo un usuario', 'registrar usuario', 'nueva cuenta', 'nuevo usuario', 'usuario'], respuesta: 'Como administrador, abre Usuarios, pulsa Crear usuario, completa sus datos y asigna el rol y estado antes de guardar.', ruta: '/usuarios', enlace: 'Ir a usuarios', roles: ADMIN },
  { pregunta: '¿Cómo cambio el rol o estado de un usuario?', palabras: ['cambiar rol', 'cambio el rol', 'activar usuario', 'desactivar usuario', 'estado de usuario', 'editar usuario'], respuesta: 'En Usuarios busca la cuenta y pulsa Editar. Puedes actualizar sus datos, rol y estado; una cuenta inactiva no puede iniciar sesión.', ruta: '/usuarios', enlace: 'Ir a usuarios', roles: ADMIN },
  { pregunta: '¿Qué puede hacer cada rol?', palabras: ['roles', 'cada rol', 'diferencia entre medico y administrador', 'permisos del medico', 'permisos del administrador'], respuesta: 'El administrador gestiona trabajadores, empresas y usuarios. El médico registra trabajadores y realiza y consulta evaluaciones.', ruta: '/usuarios', enlace: 'Ir a usuarios', roles: ADMIN }
];

export function normalizarPregunta(texto: string): string {
  return texto.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, ' ').trim().replace(/\s+/g, ' ');
}

export function buscarTema(pregunta: string, rol: RolAsistente): TemaAsistente | undefined {
  const texto = normalizarPregunta(pregunta);
  const permitidos = TEMAS_ASISTENTE.filter(tema => tema.roles.includes(rol));
  const exacto = permitidos.find(tema => normalizarPregunta(tema.pregunta) === texto);
  if (exacto) return exacto;
  let encontrado: TemaAsistente | undefined;
  let mejor = 0;
  for (const tema of permitidos) {
    for (const palabra of tema.palabras) {
      const clave = normalizarPregunta(palabra);
      if (clave.length > mejor && (` ${texto} `).includes(` ${clave} `)) {
        encontrado = tema;
        mejor = clave.length;
      }
    }
  }
  return encontrado;
}
