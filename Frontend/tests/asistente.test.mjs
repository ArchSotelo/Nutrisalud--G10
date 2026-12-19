import assert from 'node:assert/strict';
import { test } from 'node:test';
import { buscarTema, normalizarPregunta, TEMAS_ASISTENTE } from '../src/app/asistente-preguntas';

test('cada pregunta sugerida devuelve su propia respuesta para los roles permitidos', () => {
  for (const tema of TEMAS_ASISTENTE) {
    for (const rol of tema.roles) assert.equal(buscarTema(tema.pregunta, rol), tema, `${rol}: ${tema.pregunta}`);
  }
});

test('ignora mayúsculas, tildes y signos en las preguntas', () => {
  assert.equal(normalizarPregunta(' ¿CÓMO consulto el historial? '), 'como consulto el historial');
  assert.equal(buscarTema('COMO REGISTRO UNA EVALUACION DE IMC', 'MEDICO')?.pregunta, '¿Cómo registro una evaluación de IMC?');
});

test('prioriza frases específicas sobre palabras generales', () => {
  assert.equal(buscarTema('¿Cómo calculo el IMC?', 'MEDICO')?.pregunta, '¿Cómo calcula el sistema el IMC?');
  assert.equal(buscarTema('Necesito ver el resultado en PDF de IMC', 'MEDICO')?.pregunta, '¿Cómo veo o descargo un resultado en PDF?');
  assert.equal(buscarTema('Hubo un error al enviar correo', 'MEDICO')?.pregunta, '¿Por qué no se envió el correo?');
  assert.equal(buscarTema('Quiero buscar por apellido', 'MEDICO')?.pregunta, '¿Cómo busco un trabajador?');
});

test('aplica el rol y no inventa respuestas para temas desconocidos', () => {
  assert.equal(buscarTema('¿Cómo creo un usuario?', 'MEDICO'), undefined);
  assert.equal(buscarTema('¿Cómo registro una prueba de salto?', 'ADMIN'), undefined);
  assert.equal(buscarTema('¿Cuál es el clima?', 'MEDICO'), undefined);
});
