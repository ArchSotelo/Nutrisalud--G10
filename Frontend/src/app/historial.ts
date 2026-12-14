import { DatePipe, DecimalPipe, formatDate } from '@angular/common';
import { Component, computed, ElementRef, inject, OnInit, signal, ViewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Api, clasificaciones, DashboardGrupo, Empresa, Imc, mensajeError, Salto, Trabajador } from './api';
import { generarReporteImc } from './reporte-imc-pdf';
import { generarReporteSalto } from './reporte-salto-pdf';

type TipoEvaluacion = 'imc' | 'salto';
type FiltroEvaluacion = TipoEvaluacion | 'ambas';
type FilaHistorial = ({ tipo: 'imc'; registro: Imc } | { tipo: 'salto'; registro: Salto }) &
  { id: number; valor: number; unidad: string };

@Component({
  selector: 'app-historial',
  imports: [FormsModule, DatePipe, DecimalPipe],
  templateUrl: './historial.html',
  styleUrl: './historial.css'
})
export class Historial implements OnInit {
  @ViewChild('modalDetalle') private modalDetalle!: ElementRef<HTMLDialogElement>;
  private readonly api = inject(Api);
  readonly errorPdf = signal('');
  private readonly ruta = inject(ActivatedRoute);
  readonly trabajadores = signal<Trabajador[]>([]);
  readonly empresas = signal<Empresa[]>([]);
  readonly idEmpresa = signal<number | null>(null);
  readonly busquedaTrabajador = signal('');
  readonly idAplicado = signal<number | null>(null);
  readonly grupo = signal<DashboardGrupo | null>(null);
  readonly tipoAplicado = signal<FiltroEvaluacion>('imc');
  readonly historial = signal<FilaHistorial[]>([]);
  readonly detalle = signal<FilaHistorial | null>(null);
  readonly error = signal('');
  readonly ocupado = signal(false);
  readonly clasificaciones = clasificaciones;
  readonly trabajadoresFiltrados = computed(() => {
    const empresa = this.idEmpresa();
    const terminos = normalizarBusqueda(this.busquedaTrabajador()).trim().split(/\s+/).filter(Boolean);
    return this.trabajadores().filter(trabajador => {
      if (empresa !== null && trabajador.idEmpresa !== empresa) return false;
      const datos = normalizarBusqueda(
        `${trabajador.nombres} ${trabajador.apellidos} ${trabajador.tipoDocumento} ${trabajador.nroDocumento}`);
      return terminos.every(termino => datos.includes(termino));
    });
  });
  readonly empresaAplicada = computed(() => this.empresas().find(empresa => empresa.idEmpresa === this.grupo()?.idEmpresa));
  readonly persona = computed(() => this.trabajadores().find(t => t.idTrabajador === this.idAplicado()));
  readonly pagina = signal(1);
  readonly porPagina = 6;
  readonly totalPaginas = computed(() => Math.max(1, Math.ceil(this.historial().length / this.porPagina)));
  readonly paginaActual = computed(() => Math.min(this.pagina(), this.totalPaginas()));
  readonly visibles = computed(() => this.historial().slice((this.paginaActual() - 1) * this.porPagina, this.paginaActual() * this.porPagina));
  readonly imcs = computed(() => this.historial().filter(f => f.tipo === 'imc'));
  readonly puntosImc = computed(() => this.imcs().slice(0, 8).reverse());
  readonly escalaImc = computed(() => {
    const valores = this.puntosImc().map(fila => fila.valor);
    return { minimo: Math.max(0, Math.floor((Math.min(18.5, ...valores) - 2) / 5) * 5),
      maximo: Math.ceil((Math.max(25, ...valores) + 2) / 5) * 5 };
  });
  posicionX(indice: number): number {
    const cantidad = this.puntosImc().length;
    return cantidad === 1 ? 300 : 35 + indice * 530 / (cantidad - 1);
  }
  posicionY(valor: number): number {
    const { minimo, maximo } = this.escalaImc();
    return 160 - (valor - minimo) * 140 / (maximo - minimo);
  }
  readonly lineaImc = computed(() => this.puntosImc().map((fila, indice) =>
    `${this.posicionX(indice)},${this.posicionY(fila.valor)}`).join(' '));
  readonly saltos = computed(() => this.historial().filter(f => f.tipo === 'salto'));
  readonly ultimoImc = computed(() => this.imcs()[0]);
  readonly ultimoSalto = computed(() => this.saltos()[0]);
  readonly categorias = computed(() => (['BAJO_PESO', 'NORMAL', 'SOBREPESO', 'OBESIDAD'] as const).map(categoria => ({
    codigo: categoria, etiqueta: this.clasificaciones[categoria], cantidad: this.imcs().filter(f => f.tipo === 'imc' && f.registro.clasificacion === categoria).length
  })));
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
  periodo = 'completo';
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

  cambiarBusquedaTrabajador(termino: string) {
    this.busquedaTrabajador.set(termino);
    if (this.idTrabajador !== null &&
        !this.trabajadoresFiltrados().some(trabajador => trabajador.idTrabajador === this.idTrabajador)) {
      this.cambiarTrabajador(null);
      this.limpiarResultados();
      this.error.set('');
    }
  }

  cambiarTrabajador(id: number | null) {
    if (id !== null && this.idTrabajador === null) {
      this.tipo = 'ambas';
      this.periodo = 'completo';
      this.desde = '';
      this.hasta = '';
    } else if (id === null && this.tipo === 'ambas') {
      this.tipo = 'imc';
    }
    this.idTrabajador = id;
  }

  actualizar() {
    if (this.idTrabajador !== null || (this.idEmpresa() !== null && this.desde && this.hasta)) void this.aplicar();
    else { this.limpiarResultados(); this.error.set(''); }
  }

  cambiarPeriodo(periodo: string) {
    this.periodo = periodo;
    if (periodo === 'completo') { this.desde = ''; this.hasta = ''; this.actualizar(); }
    else if (periodo === '30') {
      const hoy = new Date();
      this.hasta = formatDate(hoy, 'yyyy-MM-dd', 'en-US', '-0500');
      const inicio = new Date(this.hasta + 'T00:00:00Z');
      inicio.setUTCDate(inicio.getUTCDate() - 29);
      this.desde = inicio.toISOString().slice(0, 10);
      this.actualizar();
    }
  }

  limpiarFiltros() {
    this.idEmpresa.set(null); this.busquedaTrabajador.set(''); this.idTrabajador = null;
    this.tipo = 'imc'; this.periodo = 'completo';
    this.desde = ''; this.hasta = ''; this.error.set(''); this.limpiarResultados();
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
        filas.sort((a, b) => {
          const diferencia = Date.parse(b.fechaEvaluacion) - Date.parse(a.fechaEvaluacion);
          // Las fechas llegan en UTC y pueden distinguirse hasta los microsegundos.
          return diferencia || b.fechaEvaluacion.slice(0, -1).localeCompare(a.fechaEvaluacion.slice(0, -1));
        });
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
      this.errorPdf.set('');
      this.modalDetalle.nativeElement.showModal();
    });
  }

  abrirPdf(fila: FilaHistorial) {
    this.errorPdf.set('');
    try {
      const trabajador = this.trabajadores().find(t => t.idTrabajador === fila.registro.idTrabajador);
      const documento = trabajador ? `${trabajador.tipoDocumento} ${trabajador.nroDocumento}` : 'Sin información';
      const pdf = fila.tipo === 'imc'
        ? generarReporteImc(fila.registro, documento, this.clasificaciones[fila.registro.clasificacion])
        : generarReporteSalto(fila.registro, documento);
      const url = URL.createObjectURL(pdf);
      const enlace = document.createElement('a');
      enlace.href = url; enlace.target = '_blank'; enlace.rel = 'noopener noreferrer'; enlace.click();
      window.setTimeout(() => URL.revokeObjectURL(url), 5 * 60_000);
    } catch {
      this.errorPdf.set('No se pudo generar el PDF. Inténtalo nuevamente.');
    }
  }

  private limpiarResultados() {
    this.pagina.set(1);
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

function normalizarBusqueda(texto: string): string {
  return texto.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();
}

function filaHistorial(registro: Imc | Salto): FilaHistorial {
  return 'idImc' in registro
    ? { tipo: 'imc', registro, id: registro.idImc, valor: registro.imc, unidad: 'kg/m²' }
    : { tipo: 'salto', registro, id: registro.idSalto, valor: registro.alturaSaltoCm, unidad: registro.unidadAlturaSalto };
}
