import { DecimalPipe } from '@angular/common';
import { Component, computed, input, OnChanges, signal } from '@angular/core';
import { clasificaciones, Imc, Salto } from './api';

type ClasificacionImc = Imc['clasificacion'];

interface ResultadoTrabajador {
  id: number;
  nombre: string;
  valor: number;
  clasificacion: ClasificacionImc | null;
  potencia: number | null;
}

@Component({
  selector: 'app-analisis-grupal',
  imports: [DecimalPipe],
  templateUrl: './analisis-grupal.html',
  styleUrl: './analisis-grupal.css'
})
export class AnalisisGrupal implements OnChanges {
  readonly tipo = input.required<'IMC' | 'SALTO_VERTICAL'>();
  readonly evaluaciones = input.required<readonly (Imc | Salto)[]>();
  readonly esImc = computed(() => this.tipo() === 'IMC');
  readonly titulo = computed(() => this.esImc() ? 'Análisis grupal de IMC' : 'Análisis grupal de salto vertical');
  readonly unidad = computed(() => this.esImc() ? 'kg/m²' : 'cm');
  readonly delTipo = computed(() => this.evaluaciones().filter(evaluacion => ('idImc' in evaluacion) === this.esImc()));

  readonly resultados = computed(() => {
    const ultimos = new Map<number, ResultadoTrabajador>();
    for (const evaluacion of this.delTipo()) {
      const id = evaluacion.idTrabajador;
      if (ultimos.has(id)) continue;
      const nombre = `${evaluacion.trabajador.nombres} ${evaluacion.trabajador.apellidos}`;
      const resultado = 'idImc' in evaluacion
        ? { id, nombre, valor: evaluacion.imc, clasificacion: evaluacion.clasificacion, potencia: null }
        : { id, nombre, valor: evaluacion.alturaSaltoCm, clasificacion: null, potencia: evaluacion.indicadorRendimiento };
      ultimos.set(id, resultado);
    }
    return [...ultimos.values()].sort((a, b) => b.valor - a.valor || a.nombre.localeCompare(b.nombre, 'es'));
  });
  readonly promedio = computed(() => promedio(this.resultados().map(resultado => resultado.valor)));
  readonly promedioPotencia = computed(() => promedio(this.resultados().flatMap(
    resultado => resultado.potencia === null ? [] : [resultado.potencia])));
  readonly distribucion = computed(() => {
    const resultados = this.resultados();
    if (this.esImc()) {
      return (['BAJO_PESO', 'NORMAL', 'SOBREPESO', 'OBESIDAD'] as const).map(categoria => ({
        etiqueta: clasificaciones[categoria],
        cantidad: resultados.filter(resultado => resultado.clasificacion === categoria).length
      }));
    }
    const media = this.promedio();
    if (media === null) return [];
    return [
      { etiqueta: 'Por debajo del promedio', cantidad: resultados.filter(resultado => resultado.valor < media).length },
      { etiqueta: 'En el promedio', cantidad: resultados.filter(resultado => resultado.valor === media).length },
      { etiqueta: 'Por encima del promedio', cantidad: resultados.filter(resultado => resultado.valor > media).length }
    ];
  });

  readonly maximo = computed(() => Math.max(1, this.resultados()[0]?.valor ?? 0));
  readonly porPagina = 8;
  readonly pagina = signal(1);
  readonly totalPaginas = computed(() => Math.max(1, Math.ceil(this.resultados().length / this.porPagina)));
  readonly visibles = computed(() => {
    const inicio = (this.pagina() - 1) * this.porPagina;
    return this.resultados().slice(inicio, inicio + this.porPagina);
  });

  ngOnChanges() {
    this.pagina.set(1);
  }

  ancho(valor: number) {
    return 100 * valor / this.maximo();
  }
}

function promedio(valores: number[]) {
  if (!valores.length) return null;
  const totalCentimos = valores.reduce((total, valor) => total + Math.round(valor * 100), 0);
  return Math.round(totalCentimos / valores.length) / 100;
}
