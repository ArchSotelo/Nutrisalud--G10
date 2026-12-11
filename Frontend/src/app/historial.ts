import { DatePipe, DecimalPipe, formatDate } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Api, clasificaciones, DashboardGrupo, Empresa, Imc, mensajeError, Salto, Trabajador } from './api';

type TipoEvaluacion = 'imc' | 'salto';
type FiltroEvaluacion = TipoEvaluacion | 'ambas';
type FilaHistorial = ({ tipo: 'imc'; registro: Imc } | { tipo: 'salto'; registro: Salto }) &
  { id: number; valor: number; unidad: string };

@Component({
  selector: 'app-historial',
  imports: [FormsModule, DatePipe, DecimalPipe],
  templateUrl: './historial.html'
})
export class Historial implements OnInit {
  private readonly api = inject(Api);
  private readonly ruta = inject(ActivatedRoute);
  readonly trabajadores = signal<Trabajador[]>([]);
  readonly empresas = signal<Empresa[]>([]);
  readonly idEmpresa = signal<number | null>(null);
  readonly idAplicado = signal<number | null>(null);
  readonly grupo = signal<DashboardGrupo | null>(null);
  readonly tipoAplicado = signal<FiltroEvaluacion>('imc');
  readonly historial = signal<FilaHistorial[]>([]);
  readonly detalle = signal<FilaHistorial | null>(null);
  readonly error = signal('');
  readonly ocupado = signal(false);
  readonly clasificaciones = clasificaciones;
  readonly trabajadoresPorEmpresa = computed(() => {
    const empresa = this.idEmpresa();
    return this.trabajadores().filter(t => empresa === null || t.idEmpresa === empresa);
  });
  readonly empresaAplicada = computed(() => this.empresas().find(empresa => empresa.idEmpresa === this.grupo()?.idEmpresa));
  readonly persona = computed(() => this.trabajadores().find(t => t.idTrabajador === this.idAplicado()));
  readonly ultimo = computed(() => this.historial()[0] ?? null);
  readonly variacion = computed(() => {
    const filas = this.historial();
    return this.tipoAplicado() !== 'ambas' && filas.length > 1 ? filas[0].valor - filas[filas.length - 1].valor : null;
  });
  readonly resultadosRecientes = computed(() => {
    const filas = this.historial();
    if (!this.grupo()) return filas.slice(0, 6).reverse();

    const ultimos = new Map<number, FilaHistorial>();
    for (const fila of filas) {
      if (!ultimos.has(fila.registro.idTrabajador)) {
        ultimos.set(fila.registro.idTrabajador, fila);
        if (ultimos.size === 6) break;
      }
    }
    return [...ultimos.values()];
  });
  readonly escala = computed(() => Math.max(1, ...this.resultadosRecientes().map(fila => fila.valor)));
  idTrabajador: number | null = null;
  tipo: FiltroEvaluacion = 'imc';
  desde = '';
  hasta = '';

  async ngOnInit() {
    await this.operar(async () => {
      const [trabajadores, empresas] = await Promise.all([this.api.listarTrabajadores(), this.api.listarEmpresas()]);
      this.trabajadores.set(trabajadores);
      this.empresas.set(empresas);
    });
    const id = Number(this.ruta.snapshot.queryParamMap.get('trabajador'));
    if (this.trabajadores().some(persona => persona.idTrabajador === id)) {
      this.cambiarTrabajador(id);
      const tipo = this.ruta.snapshot.queryParamMap.get('tipo');
      if (tipo === 'imc' || tipo === 'salto') this.tipo = tipo;
      await this.aplicar();
    }
  }

  cambiarEmpresa(empresa: number | null) {
    this.idEmpresa.set(empresa);
    this.cambiarTrabajador(null);
  }

  cambiarTrabajador(id: number | null) {
    if (id !== null && this.idTrabajador === null) {
      this.tipo = 'ambas';
      this.desde = '';
      this.hasta = '';
    } else if (id === null && this.tipo === 'ambas') {
      this.tipo = 'imc';
    }
    this.idTrabajador = id;
  }

  aplicar() {
    const id = this.idTrabajador;
    const empresa = this.idEmpresa();
    const tipo = this.tipo;
    const desde = this.desde;
    const hasta = this.hasta;
    if (desde && hasta && desde > hasta) {
      this.error.set('La fecha inicial debe ser anterior o igual a la fecha final.');
      return;
    }
    if (id === null) {
      if (empresa === null || !desde || !hasta) {
        this.error.set('Selecciona una empresa y ambas fechas para consultar el grupo.');
        return;
      }
      return this.operar(async () => {
        this.limpiarResultados();
        const tipoGrupo = tipo === 'salto' ? 'salto' : 'imc';
        const resultado = await this.api.dashboardGrupal(empresa, tipoGrupo === 'imc' ? 'IMC' : 'SALTO_VERTICAL', desde, hasta);
        this.historial.set(resultado.evaluaciones.map(filaHistorial));
        this.grupo.set(resultado);
        this.tipoAplicado.set(tipoGrupo);
      });
    }
    return this.operar(async () => {
      this.limpiarResultados();
      const [imc, saltos] = await Promise.all([
        tipo === 'salto' ? [] : this.api.historialImc(id),
        tipo === 'imc' ? [] : this.api.historialSalto(id)
      ]);
      const filas = [...imc, ...saltos];
      if (tipo === 'ambas') {
        filas.sort((a, b) => Date.parse(b.fechaEvaluacion) - Date.parse(a.fechaEvaluacion));
      }
      this.historial.set(filas.filter(fila => {
        const dia = formatDate(fila.fechaEvaluacion, 'yyyy-MM-dd', 'en-US', '-0500');
        return (!desde || dia >= desde) && (!hasta || dia <= hasta);
      }).map(filaHistorial));
      this.idAplicado.set(id);
      this.tipoAplicado.set(tipo);
    });
  }

  verEvaluacion(fila: FilaHistorial) {
    return this.operar(async () => {
      this.detalle.set(null);
      const evaluacion = fila.tipo === 'imc' ? await this.api.consultarImc(fila.id) : await this.api.consultarSalto(fila.id);
      this.detalle.set(filaHistorial(evaluacion));
    });
  }

  private limpiarResultados() {
    this.historial.set([]);
    this.grupo.set(null);
    this.idAplicado.set(null);
    this.detalle.set(null);
  }

  private async operar(accion: () => Promise<void>) {
    if (this.ocupado()) return;
    this.ocupado.set(true);
    this.error.set('');
    try {
      await accion();
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }
}

function filaHistorial(registro: Imc | Salto): FilaHistorial {
  return 'idImc' in registro
    ? { tipo: 'imc', registro, id: registro.idImc, valor: registro.imc, unidad: 'kg/m²' }
    : { tipo: 'salto', registro, id: registro.idSalto, valor: registro.alturaSaltoCm, unidad: registro.unidadAlturaSalto };
}
