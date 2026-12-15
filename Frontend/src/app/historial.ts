import { DatePipe, DecimalPipe, formatDate, NgTemplateOutlet } from '@angular/common';
import { Component, computed, ElementRef, inject, OnInit, signal, ViewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { AnalisisGrupal } from './analisis-grupal';
import { Api, clasificaciones, DashboardEvaluaciones, FiltrosDashboard, Empresa, Imc, mensajeError, Salto, Trabajador } from './api';
import { generarReporteImc } from './reporte-imc-pdf';
import { generarReporteSalto } from './reporte-salto-pdf';
import { GraficoEvolucion } from './grafico-evolucion';

type FiltroEvaluacion = FiltrosDashboard['tipo'];
type FilaHistorial = ({ tipo: 'imc'; registro: Imc } | { tipo: 'salto'; registro: Salto }) &
  { id: number; valor: number; unidad: string };

@Component({
  selector: 'app-historial',
  imports: [FormsModule, DatePipe, DecimalPipe, NgTemplateOutlet, GraficoEvolucion, AnalisisGrupal],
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
  readonly consulta = signal<DashboardEvaluaciones | null>(null);
  readonly consultaGrupal = computed(() => {
    const consulta = this.consulta();
    return consulta && consulta.idEmpresa !== null && consulta.idTrabajador === null ? consulta : null;
  });
  readonly tipoAplicado = computed(() => this.consulta()?.tipo ?? 'AMBAS');
  readonly historial = computed(() => (this.consulta()?.evaluaciones ?? []).map(filaHistorial));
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
  readonly empresaAplicada = computed(() => this.empresas().find(empresa => empresa.idEmpresa === this.consulta()?.idEmpresa));
  readonly persona = computed(() => this.trabajadores().find(t => t.idTrabajador === this.consulta()?.idTrabajador));
  readonly pagina = signal(1);
  readonly porPagina = 6;
  readonly totalPaginas = computed(() => Math.max(1, Math.ceil(this.historial().length / this.porPagina)));
  readonly paginaActual = computed(() => Math.min(this.pagina(), this.totalPaginas()));
  readonly visibles = computed(() => this.historial().slice((this.paginaActual() - 1) * this.porPagina, this.paginaActual() * this.porPagina));
  readonly imcs = computed(() => this.historial().filter(f => f.tipo === 'imc'));
  readonly saltos = computed(() => this.historial().filter(f => f.tipo === 'salto'));
  readonly puntosImc = computed(() => this.imcs().slice(0, 8).map(puntoEvolucion));
  readonly puntosSalto = computed(() => this.saltos().slice(0, 8).map(puntoEvolucion));
  readonly ultimoImc = computed(() => this.imcs()[0]);
  readonly ultimoSalto = computed(() => this.saltos()[0]);
  readonly variacionImc = computed(() => diferencia(this.ultimoImc()?.valor, this.imcs()[1]?.valor));
  readonly variacionAltura = computed(() => diferencia(this.ultimoSalto()?.valor, this.saltos()[1]?.valor));
  readonly variacionPotencia = computed(() => diferencia(
    this.ultimoSalto()?.registro.indicadorRendimiento, this.saltos()[1]?.registro.indicadorRendimiento));
  readonly categorias = computed(() => (['BAJO_PESO', 'NORMAL', 'SOBREPESO', 'OBESIDAD'] as const).map(categoria => ({
    codigo: categoria, etiqueta: this.clasificaciones[categoria], cantidad: this.imcs().filter(f => f.tipo === 'imc' && f.registro.clasificacion === categoria).length
  })));
  idTrabajador: number | null = null;
  tipo: FiltroEvaluacion = 'AMBAS';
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
      this.idTrabajador = id;
      const tipo = this.ruta.snapshot.queryParamMap.get('tipo');
      if (tipo === 'imc') this.tipo = 'IMC';
      if (tipo === 'salto') this.tipo = 'SALTO_VERTICAL';
      await this.aplicar();
    }
  }

  cambiarEmpresa(empresa: number | null) {
    this.idEmpresa.set(empresa);
    if (empresa !== null && !this.trabajadores().some(trabajador =>
      trabajador.idTrabajador === this.idTrabajador && trabajador.idEmpresa === empresa)) {
      this.idTrabajador = null;
    }
    this.actualizar();
  }

  cambiarBusquedaTrabajador(termino: string) {
    this.busquedaTrabajador.set(termino);
    if (this.idTrabajador !== null &&
        !this.trabajadoresFiltrados().some(trabajador => trabajador.idTrabajador === this.idTrabajador)) {
      this.idTrabajador = null;
      this.actualizar();
    }
  }

  hayFiltros() {
    return this.idEmpresa() !== null || this.idTrabajador !== null ||
      this.tipo !== 'AMBAS' || Boolean(this.desde || this.hasta);
  }

  actualizar() {
    if (this.hayFiltros()) void this.aplicar();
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
    this.tipo = 'AMBAS'; this.periodo = 'completo';
    this.desde = ''; this.hasta = ''; this.error.set(''); this.limpiarResultados();
  }

  aplicar() {
    if (this.ocupado() || !this.hayFiltros()) return;
    if (this.desde && this.hasta && this.desde > this.hasta) {
      this.limpiarResultados();
      this.error.set('La fecha inicial debe ser anterior o igual a la fecha final.');
      return;
    }
    return this.operar(async () => {
      this.limpiarResultados();
      this.consulta.set(await this.api.filtrarEvaluaciones({
        idEmpresa: this.idEmpresa(), idTrabajador: this.idTrabajador, tipo: this.tipo,
        desde: this.desde || null, hasta: this.hasta || null
      }));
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
    this.consulta.set(null);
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

function puntoEvolucion(fila: FilaHistorial) {
  return { id: fila.id, fecha: fila.registro.fechaEvaluacion, valor: fila.valor };
}

function diferencia(ultimo: number | undefined, anterior: number | undefined) {
  return ultimo === undefined || anterior === undefined ? null : Math.round((ultimo - anterior) * 100) / 100;
}
