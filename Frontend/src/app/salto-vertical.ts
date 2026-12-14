import { HttpErrorResponse } from '@angular/common/http';
import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, mensajeError, Salto, Trabajador } from './api';
import { CorreoEvaluacion } from './correo-evaluacion';
import { generarReporteSalto } from './reporte-salto-pdf';

@Component({
  selector: 'app-salto-vertical',
  imports: [FormsModule, DatePipe, DecimalPipe, RouterLink, CorreoEvaluacion],
  templateUrl: './salto-vertical.html',
  styleUrls: ['./evaluacion-imc.css', './salto-vertical.css']
})
export class SaltoVertical implements OnInit {
  private readonly api = inject(Api);
  readonly trabajadores = signal<Trabajador[]>([]);
  readonly recientes = signal<Salto[]>([]);
  readonly historial = signal<Salto[]>([]);
  readonly resultado = signal<Salto | null>(null);
  readonly previa = signal<{ altura: number; potencia: number } | null>(null);
  readonly ocupado = signal(false);
  readonly buscando = signal(false);
  readonly error = signal('');
  readonly errorRecientes = signal('');
  readonly errorHistorial = signal('');
  readonly errorBusqueda = signal('');
  readonly aviso = signal('');
  readonly filtro = signal('');
  readonly adicional = signal<Salto | null>(null);
  readonly pagina = signal(1);
  readonly porPagina = signal(6);
  readonly lista = computed(() => {
    const texto = this.normalizar(this.filtro().trim());
    const adicional = this.adicional();
    const recientes = this.recientes();
    const filas = adicional && !recientes.some(fila => fila.idSalto === adicional.idSalto) ? [adicional, ...recientes] : recientes;
    return filas.filter(fila => {
      const trabajador = this.trabajadores().find(persona => persona.idTrabajador === fila.idTrabajador);
      return !texto || this.normalizar([fila.trabajador.nombres, fila.trabajador.apellidos,
        trabajador?.tipoDocumento, trabajador?.nroDocumento, fila.idSalto].join(' ')).includes(texto);
    });
  });
  readonly ultimaPagina = computed(() => Math.max(1, Math.ceil(this.lista().length / this.porPagina())));
  readonly paginaActual = computed(() => Math.min(this.pagina(), this.ultimaPagina()));
  readonly inicio = computed(() => (this.paginaActual() - 1) * this.porPagina());
  readonly visibles = computed(() => this.lista().slice(this.inicio(), this.inicio() + this.porPagina()));
  readonly anteriores = computed(() => {
    const resultado = this.resultado();
    if (!resultado) return [];
    return this.historial().filter(fila => fila.idSalto === resultado.idSalto || fila.fechaEvaluacion < resultado.fechaEvaluacion ||
      (fila.fechaEvaluacion === resultado.fechaEvaluacion && fila.idSalto < resultado.idSalto));
  });
  readonly anterior = computed(() => this.anteriores().find(fila => fila.idSalto !== this.resultado()?.idSalto) ?? null);
  readonly tendencia = computed(() => this.anteriores().slice(0, 4).reverse());
  readonly maximo = computed(() => Math.max(1, ...this.tendencia().map(fila => fila.alturaSaltoCm)));
  idTrabajador: number | null = null;
  masa: number | null = null;
  pie: number | null = null;
  alcance: number | null = null;
  observaciones = '';

  ngOnInit() {
    void this.cargarTrabajadores();
    void this.cargarRecientes();
  }
  async cargarTrabajadores() {
    try { this.trabajadores.set(await this.api.listarTrabajadores()); }
    catch (error) { this.error.set(mensajeError(error)); }
  }
  async cargarRecientes() {
    this.errorRecientes.set('');
    try { this.recientes.set(await this.api.listarSaltosRecientes()); }
    catch (error) { this.errorRecientes.set(mensajeError(error)); }
  }
  actualizarPrevia(form: NgForm) {
    this.resultado.set(null);
    this.historial.set([]);
    this.errorHistorial.set('');
    this.aviso.set('');
    this.error.set('');
    this.previa.set(null);
    if (form.invalid || this.idTrabajador === null || this.masa === null || this.pie === null || this.alcance === null) return;
    const masa = this.centimos(this.masa), pie = this.centimos(this.pie), alcance = this.centimos(this.alcance);
    if (masa === null || pie === null || alcance === null) {
      this.error.set('Ingresa las medidas con un máximo de dos decimales.');
      return;
    }
    const diferencia = alcance - pie;
    const potencia = Math.round((607 * diferencia + 453 * masa - 2_055_000) / 10) / 100;
    if (diferencia <= 0 || diferencia > 15000 || potencia <= 0) {
      this.error.set('El salto debe superar el alcance de pie por un máximo de 150 cm y producir una potencia positiva.');
      return;
    }
    this.previa.set({ altura: diferencia / 100, potencia });
  }
  limpiar(form: NgForm) {
    form.resetForm({ idTrabajador: null, masa: null, pie: null, alcance: null, observaciones: '' });
    this.previa.set(null); this.resultado.set(null); this.historial.set([]);
    this.error.set(''); this.errorHistorial.set(''); this.aviso.set('');
  }
  async guardar(form: NgForm) {
    if (this.ocupado() || form.invalid || !this.previa() || this.idTrabajador === null || this.masa === null || this.pie === null || this.alcance === null) return;
    this.ocupado.set(true); this.error.set(''); this.aviso.set('');
    try {
      const guardada = await this.api.registrarSalto({ idTrabajador: this.idTrabajador, masaKg: this.masa,
        alcancePieCm: this.pie, alcanceSaltoCm: this.alcance, observaciones: this.observaciones.trim() || null });
      this.previa.set(null); this.resultado.set(guardada); this.aviso.set('Prueba guardada.');
      await Promise.all([this.cargarRecientes(), this.cargarHistorial(guardada)]);
    } catch (error) { this.error.set(mensajeError(error)); }
    finally { this.ocupado.set(false); }
  }
  cambiarBusqueda(texto: string) { this.filtro.set(texto); this.adicional.set(null); this.errorBusqueda.set(''); this.pagina.set(1); }
  async buscar() {
    const texto = this.filtro().trim();
    if (!/^[0-9]+$/.test(texto) || this.buscando()) return;
    const id = Number(texto);
    if (!Number.isSafeInteger(id) || id <= 0) return;
    this.buscando.set(true); this.errorBusqueda.set('');
    try {
      const fila = await this.api.consultarSalto(id);
      if (this.filtro().trim() === texto) this.adicional.set(fila);
    } catch (error) {
      if (this.filtro().trim() === texto && !(error instanceof HttpErrorResponse && error.status === 404)) this.errorBusqueda.set(mensajeError(error));
    } finally { this.buscando.set(false); }
  }
  async ver(fila: Salto) {
    if (this.ocupado()) return;
    this.previa.set(null); this.resultado.set(fila); this.historial.set([]); this.aviso.set('');
    await this.cargarHistorial(fila);
  }
  abrirPdf(fila: Salto) {
    this.error.set('');
    try {
      const url = URL.createObjectURL(generarReporteSalto(fila, this.documento(fila.idTrabajador)));
      const enlace = document.createElement('a');
      enlace.href = url;
      enlace.target = '_blank';
      enlace.rel = 'noopener noreferrer';
      enlace.click();
      // Se conserva la URL mientras el visor del navegador carga el documento.
      window.setTimeout(() => URL.revokeObjectURL(url), 5 * 60_000);
    } catch {
      this.error.set('No se pudo generar el PDF de la prueba. Inténtalo nuevamente.');
    }
  }
  documento(id: number) {
    const persona = this.trabajadores().find(fila => fila.idTrabajador === id);
    return persona ? persona.tipoDocumento + ' ' + persona.nroDocumento : 'Sin información';
  }
  private async cargarHistorial(fila: Salto) {
    this.errorHistorial.set('');
    try {
      const historial = await this.api.historialSalto(fila.idTrabajador);
      if (this.resultado()?.idSalto === fila.idSalto) this.historial.set(historial);
    } catch (error) {
      if (this.resultado()?.idSalto === fila.idSalto) this.errorHistorial.set(mensajeError(error));
    }
  }
  private centimos(valor: number) {
    const entero = Math.round(valor * 100);
    return Number.isFinite(valor) && Math.abs(valor * 100 - entero) < 0.000001 ? entero : null;
  }
  private normalizar(texto: string) { return texto.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase(); }
}
