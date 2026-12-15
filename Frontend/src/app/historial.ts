import { DatePipe, DecimalPipe, formatDate, NgTemplateOutlet } from '@angular/common';
import { Component, computed, ElementRef, inject, OnInit, signal, ViewChild } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { AnalisisGrupal } from './analisis-grupal';
import { Api, clasificaciones, DashboardEvaluaciones, documentoTrabajador, FiltrosDashboard, Empresa, Imc, mensajeError, Salto, TrabajadorSugerido } from './api';
import { BuscadorTrabajador } from './buscador-trabajador';
import { generarReporteImc } from './reporte-imc-pdf';
import { generarReporteSalto } from './reporte-salto-pdf';
import { GraficoEvolucion } from './grafico-evolucion';

type FiltroEvaluacion = FiltrosDashboard['tipo'];
type FilaHistorial = ({ tipo: 'imc'; registro: Imc } | { tipo: 'salto'; registro: Salto }) &
  { id: number; valor: number; unidad: string };

@Component({
  selector: 'app-historial',
  imports: [FormsModule, DatePipe, DecimalPipe, NgTemplateOutlet, GraficoEvolucion, AnalisisGrupal, BuscadorTrabajador],
  templateUrl: './historial.html',
  styleUrl: './historial.css'
})
export class Historial implements OnInit {
  @ViewChild('modalDetalle') private modalDetalle!: ElementRef<HTMLDialogElement>;
  private readonly api = inject(Api);
  readonly errorPdf = signal('');
  private readonly ruta = inject(ActivatedRoute);
  readonly empresas = signal<Empresa[]>([]);
  readonly idEmpresa = signal<number | null>(null);
  readonly trabajador = signal<TrabajadorSugerido | null>(null);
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
  readonly empresaAplicada = computed(() => this.empresas().find(empresa => empresa.idEmpresa === this.consulta()?.idEmpresa));
  readonly persona = computed(() => {
    const trabajador = this.trabajador();
    return trabajador?.idTrabajador === this.consulta()?.idTrabajador ? trabajador : null;
  });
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
  tipo: FiltroEvaluacion = 'AMBAS';
  periodo = 'completo';
  desde = '';
  hasta = '';

  async ngOnInit() {
    const id = Number(this.ruta.snapshot.queryParamMap.get('trabajador'));
    await this.operar(async () => {
      const empresas = await this.api.listarEmpresas();
      this.empresas.set(empresas);
      if (Number.isSafeInteger(id) && id > 0) {
        const trabajador = await this.api.consultarTrabajador(id);
        const empresa = empresas.find(fila => fila.idEmpresa === trabajador.idEmpresa);
        this.trabajador.set({ ...trabajador, empresa: empresa?.razonSocial ?? `Empresa ${trabajador.idEmpresa}` });
      }
    });
    if (this.trabajador()) {
      const tipo = this.ruta.snapshot.queryParamMap.get('tipo');
      if (tipo === 'imc') this.tipo = 'IMC';
      if (tipo === 'salto') this.tipo = 'SALTO_VERTICAL';
      await this.aplicar();
    }
  }

  cambiarEmpresa(empresa: number | null) {
    this.idEmpresa.set(empresa);
    if (empresa !== null && this.trabajador()?.idEmpresa !== empresa) this.trabajador.set(null);
    this.actualizar();
  }

  hayFiltros() {
    return this.idEmpresa() !== null || this.trabajador() !== null ||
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

  limpiarFiltros(filtros: NgForm) {
    this.idEmpresa.set(null); this.trabajador.set(null);
    this.tipo = 'AMBAS'; this.periodo = 'completo';
    this.desde = ''; this.hasta = ''; this.error.set(''); this.limpiarResultados();
    filtros.resetForm({ empresa: null, trabajador: null, tipo: this.tipo, periodo: this.periodo, desde: '', hasta: '' });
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
        idEmpresa: this.idEmpresa(), idTrabajador: this.trabajador()?.idTrabajador ?? null, tipo: this.tipo,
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
      const documento = documentoTrabajador(fila.registro.trabajador);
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
