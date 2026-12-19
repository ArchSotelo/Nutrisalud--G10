import '@angular/compiler';
import { Injector, runInInjectionContext, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Api } from '../src/app/api';
import { Historial } from '../src/app/historial';
import { GraficoEvolucion } from '../src/app/grafico-evolucion';
import { AnalisisGrupal } from '../src/app/analisis-grupal';

// Probamos los cálculos de los componentes sin navegador ni peticiones HTTP.
function componente(Clase, entradas = {}, api = {}) {
  const injector = Injector.create({ providers: [
    { provide: Api, useValue: api },
    { provide: ActivatedRoute, useValue: {} }
  ] });
  const instancia = runInInjectionContext(injector, () => new Clase());
  for (const [nombre, valor] of Object.entries(entradas)) instancia[nombre] = signal(valor);
  return instancia;
}

function base(idTrabajador, dia) {
  return {
    idTrabajador,
    fechaEvaluacion: new Date(Date.UTC(2026, 11, dia, 12)).toISOString(),
    trabajador: { nombres: 'Persona', apellidos: String(idTrabajador) }
  };
}

function imc(id, dia, valor, clasificacion = 'NORMAL') {
  return { ...base(id, dia), idImc: dia, imc: valor, clasificacion };
}

function salto(id, dia, altura, potencia) {
  return { ...base(id, dia), idSalto: dia, alturaSaltoCm: altura,
    indicadorRendimiento: potencia, unidadAlturaSalto: 'cm', unidadIndicadorRendimiento: 'W' };
}

test('combinaFiltrosYReiniciaLaPagina', async () => {
  const filtros = { idEmpresa: 7, idTrabajador: 11, tipo: 'IMC', desde: '2026-12-01', hasta: '2026-12-31' };
  const vista = componente(Historial, {}, {
    async filtrarEvaluaciones(parametros) {
      assert.deepEqual(parametros, filtros);
      return { ...parametros, evaluaciones: [imc(11, 12, 23)] };
    }
  });
  vista.idEmpresa.set(7);
  vista.trabajador.set({ idEmpresa: 7, idTrabajador: 11 });
  vista.tipo = 'IMC';
  vista.desde = filtros.desde;
  vista.hasta = filtros.hasta;
  vista.pagina.set(3);
  await vista.aplicar();
  assert.equal(vista.error(), '');
  assert.equal(vista.pagina(), 1);
  assert.equal(vista.visibles()[0].valor, 23);
  assert.equal(vista.consultaGrupal(), null);
});

test('descartaResultadosSiElPeriodoEsInvalido', () => {
  const vista = componente(Historial);
  vista.consulta.set({ evaluaciones: [imc(11, 1, 23)] });
  vista.desde = '2026-12-02';
  vista.hasta = '2026-12-01';
  vista.aplicar();
  assert.match(vista.error(), /fecha inicial/);
  assert.deepEqual(vista.visibles(), []);
  assert.equal(vista.ocupado(), false);
});

test('separaVariacionesDeImcAlturaYPotencia', () => {
  const vista = componente(Historial);
  vista.consulta.set({ evaluaciones: [
    salto(11, 5, 42.1, 3671.6), imc(11, 4, 22.13), salto(11, 3, 40, 3544),
    imc(11, 2, 23.25), imc(11, 1, 21)
  ] });
  assert.equal(vista.ultimoImc().valor, 22.13);
  assert.equal(vista.ultimoSalto().valor, 42.1);
  assert.equal(vista.variacionImc(), -1.12);
  assert.equal(vista.variacionAltura(), 2.1);
  assert.equal(vista.variacionPotencia(), 127.6);
});

test('omiteVariacionesSinAntecedentes', () => {
  const vista = componente(Historial);
  vista.consulta.set({ evaluaciones: [imc(11, 2, 23), salto(11, 1, 40, 3544)] });
  assert.equal(vista.variacionImc(), null);
  assert.equal(vista.variacionAltura(), null);
  assert.equal(vista.variacionPotencia(), null);
  assert.equal(vista.puntosSalto()[0].valor, 40);
});

test('graficaLosOchoImcMasRecientesEnOrdenCronologico', () => {
  const vista = componente(Historial);
  vista.consulta.set({ evaluaciones: Array.from({ length: 9 }, (_, i) => imc(11, 9 - i, 23 - i / 10)) });
  const grafico = componente(GraficoEvolucion, { evaluaciones: vista.puntosImc(), referenciaImc: true });
  const puntos = grafico.puntosGraficados();
  assert.deepEqual(puntos.map(p => p.id), [2, 3, 4, 5, 6, 7, 8, 9]);
  assert.equal(puntos[0].valor, 22.3);
  assert.equal(puntos[7].valor, 23);
  assert.ok(puntos[0].y > puntos[7].y);
  assert.ok(grafico.escala().minimo <= 18.5 && grafico.escala().maximo >= 25);
  assert.equal(vista.puntosImc()[0].id, 9);
});

test('posicionaSaltosSegunLosDiasTranscurridos', () => {
  const vista = componente(Historial);
  vista.consulta.set({ evaluaciones: [salto(11, 5, 44, 3787), salto(11, 2, 41, 3605), salto(11, 1, 40, 3544)] });
  const grafico = componente(GraficoEvolucion, { evaluaciones: vista.puntosSalto() });
  assert.deepEqual(grafico.puntosGraficados().map(p => p.x), [50, 140, 410]);
  assert.deepEqual(grafico.puntosGraficados().map(p => p.valor), [40, 41, 44]);
});

test('distribuyeElUltimoImcDeCadaPersona', () => {
  const grupo = componente(AnalisisGrupal, { tipo: 'IMC', evaluaciones: [
    imc(11, 5, 21.01), salto(11, 4, 40, 3544), imc(12, 3, 26, 'SOBREPESO'), imc(11, 2, 31, 'OBESIDAD')
  ] });
  assert.deepEqual(grupo.resultados().map(r => r.id), [12, 11]);
  assert.equal(grupo.promedio(), 23.51);
  assert.equal(grupo.promedioPotencia(), null);
  assert.deepEqual(grupo.distribucion().map(c => c.cantidad), [0, 1, 1, 0]);
  assert.equal(grupo.ancho(26), 100);
});

test('comparaAlturasYPromediaPotenciasPorPersona', () => {
  const grupo = componente(AnalisisGrupal, { tipo: 'SALTO_VERTICAL', evaluaciones: [
    salto(11, 5, 40, 3544), salto(12, 4, 50, 4151), salto(13, 3, 30, 2937),
    salto(11, 2, 60, 4758), imc(14, 1, 23)
  ] });
  assert.equal(grupo.promedio(), 40);
  assert.equal(grupo.promedioPotencia(), 3544);
  assert.deepEqual(grupo.distribucion().map(c => c.cantidad), [1, 1, 1]);
  assert.deepEqual(grupo.visibles().map(r => grupo.ancho(r.valor)), [100, 80, 60]);
});

test('paginaElComparativoYReiniciaAlCambiarDatos', () => {
  const grupo = componente(AnalisisGrupal, { tipo: 'IMC',
    evaluaciones: Array.from({ length: 9 }, (_, i) => imc(i + 1, 1, 24 - i / 10)) });
  assert.equal(grupo.totalPaginas(), 2);
  assert.equal(grupo.visibles().length, 8);
  grupo.pagina.set(2);
  assert.deepEqual(grupo.visibles().map(r => r.id), [9]);
  grupo.evaluaciones.set([]);
  grupo.ngOnChanges();
  assert.equal(grupo.pagina(), 1);
  assert.deepEqual(grupo.visibles(), []);
  assert.equal(grupo.promedio(), null);
});
