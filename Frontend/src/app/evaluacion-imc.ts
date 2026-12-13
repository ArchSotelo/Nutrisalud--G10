import { HttpErrorResponse } from '@angular/common/http';
import { DatePipe, DecimalPipe, formatDate } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, clasificaciones, Imc, mensajeError, Trabajador } from './api';
import { generarReporteImc } from './reporte-imc-pdf';

@Component({
  selector: 'app-evaluacion-imc',
  imports: [FormsModule, DatePipe, DecimalPipe, RouterLink],
  templateUrl: './evaluacion-imc.html',
  styleUrl: './evaluacion-imc.css'
})
export class EvaluacionImc implements OnInit {
  private readonly api = inject(Api);
  readonly clasificaciones = clasificaciones;
  readonly trabajadores = signal<Trabajador[]>([]);
  readonly recientes = signal<Imc[]>([]);
  readonly historial = signal<Imc[]>([]);
  readonly resultado = signal<Imc | null>(null);
  readonly ocupado = signal(false);
  readonly error = signal('');
  readonly errorRecientes = signal('');
  readonly errorHistorial = signal('');
  readonly aviso = signal('');
  readonly filtro = signal('');
  readonly consultaAdicional = signal<Imc | null>(null);
  readonly buscando = signal(false);
  readonly errorBusqueda = signal('');
  readonly categoria = signal<Imc['clasificacion'] | ''>('');
  readonly ultimos30Dias = signal(false);
  readonly pagina = signal(1);
  readonly porPagina = signal(6);
  readonly lista = computed(() => {
    const termino = this.normalizar(this.filtro().trim());
    const categoria = this.categoria();
    const hoy = formatDate(new Date(), 'yyyy-MM-dd', 'en-US', '-0500');
    const inicio = new Date(hoy + 'T00:00:00Z');
    inicio.setUTCDate(inicio.getUTCDate() - 29);
    const desde = inicio.toISOString().slice(0, 10);
    const adicional = this.consultaAdicional();
    const recientes = this.recientes();
    const resultados = adicional && !recientes.some(fila => fila.idImc === adicional.idImc)
      ? [adicional, ...recientes] : recientes;
    return resultados.filter(fila => {
      const trabajador = this.trabajadores().find(persona => persona.idTrabajador === fila.idTrabajador);
      const coincideTexto = !termino || this.normalizar([fila.trabajador.nombres, fila.trabajador.apellidos,
        trabajador?.nroDocumento, trabajador?.tipoDocumento, fila.idImc].join(' ')).includes(termino);
      const dia = formatDate(fila.fechaEvaluacion, 'yyyy-MM-dd', 'en-US', '-0500');
      return coincideTexto && (!categoria || fila.clasificacion === categoria)
        && (!this.ultimos30Dias() || (dia >= desde && dia <= hoy));
    });
  });
  readonly ultimaPagina = computed(() => Math.max(1, Math.ceil(this.lista().length / this.porPagina())));
  readonly paginaActual = computed(() => Math.min(this.pagina(), this.ultimaPagina()));
  readonly inicioPagina = computed(() => (this.paginaActual() - 1) * this.porPagina());
  readonly visibles = computed(() => this.lista().slice(this.inicioPagina(), this.inicioPagina() + this.porPagina()));
  readonly grupos = computed(() => {
    const grupos: { fecha: string; evaluaciones: Imc[] }[] = [];
    for (const fila of this.visibles()) {
      const fecha = formatDate(fila.fechaEvaluacion, 'yyyy-MM-dd', 'en-US', '-0500');
      const ultimo = grupos[grupos.length - 1];
      if (!ultimo || ultimo.fecha !== fecha) grupos.push({ fecha, evaluaciones: [fila] });
      else ultimo.evaluaciones.push(fila);
    }
    return grupos;
  });
  readonly tendencia = computed(() => this.historial().slice(0, 6).reverse());
  readonly escalaTendencia = computed(() => Math.max(1, ...this.tendencia().map(fila => fila.imc)));
  readonly anterior = computed(() => {
    const resultado = this.resultado();
    if (!resultado) return null;
    return this.historial().find(fila => fila.idImc !== resultado.idImc
      && (fila.fechaEvaluacion < resultado.fechaEvaluacion
        || (fila.fechaEvaluacion === resultado.fechaEvaluacion && fila.idImc < resultado.idImc))) ?? null;
  });
  idTrabajador: number | null = null;
  peso: number | null = null;
  talla: number | null = null;
  observaciones = '';

  readonly previa = signal<{ valor: number; clasificacion: Imc['clasificacion'] } | null>(null);

  ngOnInit() {
    void this.cargarTrabajadores();
    void this.cargarRecientes();
  }

  async cargarTrabajadores() {
    try {
      this.trabajadores.set(await this.api.listarTrabajadores());
    } catch (error) {
      this.error.set(mensajeError(error));
    }
  }

  async cargarRecientes() {
    this.errorRecientes.set('');
    try {
      this.recientes.set(await this.api.listarImcRecientes());
    } catch (error) {
      this.errorRecientes.set(mensajeError(error));
    }
  }

  actualizarPrevia(form: NgForm) {
    this.resultado.set(null);
    this.historial.set([]);
    this.errorHistorial.set('');
    this.aviso.set('');
    this.error.set('');
    if (form.invalid || this.idTrabajador === null || this.peso === null || this.talla === null
      || !this.medidaValida(this.peso) || !this.medidaValida(this.talla)) {
      this.previa.set(null);
      return;
    }
    const peso = Math.round(this.peso * 100);
    const talla = Math.round(this.talla * 100);
    const valor = Math.round(peso * 10000 / (talla * talla)) / 100;
    const clasificacion = valor < 18.5 ? 'BAJO_PESO' : valor < 25 ? 'NORMAL' : valor < 30 ? 'SOBREPESO' : 'OBESIDAD';
    this.previa.set({ valor, clasificacion });
  }

  limpiar(form: NgForm) {
    this.idTrabajador = null;
    this.peso = null;
    this.talla = null;
    this.observaciones = '';
    form.resetForm({ idTrabajador: null, peso: null, talla: null, observaciones: '' });
    this.previa.set(null);
    this.resultado.set(null);
    this.historial.set([]);
    this.error.set('');
    this.errorHistorial.set('');
    this.aviso.set('');
  }

  async guardar(form: NgForm) {
    if (this.ocupado() || form.invalid || !this.previa() || this.idTrabajador === null
      || this.peso === null || this.talla === null || !this.medidaValida(this.peso) || !this.medidaValida(this.talla)) return;
    this.ocupado.set(true);
    this.error.set('');
    this.aviso.set('');
    try {
      const guardada = await this.api.registrarImc({
        idTrabajador: this.idTrabajador, pesoKg: this.peso, tallaM: this.talla,
        observaciones: this.observaciones.trim() || null
      });
      this.previa.set(null);
      this.resultado.set(guardada);
      this.aviso.set('Evaluación guardada. Consultando estado del correo…');
      try {
        const { estado } = await this.api.estadoNotificacionImc(guardada.idImc);
        const mensajes: Record<string, string> = {
          ENVIADO: 'Correo aceptado por el servidor de correo.',
          PENDIENTE: 'Correo pendiente de envío.',
          OMITIDO: 'Correo omitido: el envío no está autorizado.',
          POR_VERIFICAR: 'Correo pendiente de verificación o envío no confirmado. Revisa la notificación.',
          FALLIDO: 'No se pudo enviar el correo; revisa la configuración del servicio.',
          SIN_REGISTRO: 'No hay una notificación registrada.'
        };
        this.aviso.set('Evaluación guardada. ' + (mensajes[estado] ?? 'Estado del correo desconocido.'));
      } catch {
        this.aviso.set('Evaluación guardada. No se pudo consultar el estado del correo.');
      }
      await Promise.all([this.cargarRecientes(), this.cargarHistorial(guardada.idTrabajador)]);
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }

  cambiarCategoria(categoria: Imc['clasificacion'] | '') {
    this.categoria.set(categoria);
    this.pagina.set(1);
  }

  cambiarPeriodo() {
    this.ultimos30Dias.update(valor => !valor);
    this.pagina.set(1);
  }

  posicionImc(valor: number) {
    return Math.max(0, Math.min(100, (valor - 16) / 24 * 100));
  }

  abrirPdf(fila: Imc) {
    this.error.set('');
    try {
      const url = URL.createObjectURL(generarReporteImc(fila, this.documento(fila.idTrabajador), this.clasificaciones[fila.clasificacion]));
      const enlace = document.createElement('a');
      enlace.href = url;
      enlace.target = '_blank';
      enlace.rel = 'noopener noreferrer';
      enlace.click();
      window.setTimeout(() => URL.revokeObjectURL(url), 5 * 60_000);
    } catch {
      this.error.set('No se pudo generar el PDF de la evaluación. Inténtalo nuevamente.');
    }
  }

  documento(idTrabajador: number) {
    const persona = this.trabajadores().find(trabajador => trabajador.idTrabajador === idTrabajador);
    return persona ? persona.tipoDocumento + ' ' + persona.nroDocumento : 'Sin información';
  }

  cambiarBusqueda(termino: string) {
    this.filtro.set(termino);
    this.consultaAdicional.set(null);
    this.errorBusqueda.set('');
    this.pagina.set(1);
  }

  async buscar() {
    const termino = this.filtro().trim();
    if (!/^[0-9]+$/.test(termino) || this.buscando()) return;
    const id = Number(termino);
    if (!Number.isSafeInteger(id) || id <= 0) return;
    this.buscando.set(true);
    this.errorBusqueda.set('');
    try {
      const resultado = await this.api.consultarImc(id);
      if (this.filtro().trim() === termino) this.consultaAdicional.set(resultado);
    } catch (error) {
      if (this.filtro().trim() === termino && !(error instanceof HttpErrorResponse && error.status === 404)) {
        this.errorBusqueda.set(mensajeError(error));
      }
    } finally {
      this.buscando.set(false);
    }
  }

  async ver(resultado: Imc) {
    if (this.ocupado()) return;
    this.previa.set(null);
    this.resultado.set(resultado);
    this.historial.set([]);
    this.aviso.set('');
    await this.cargarHistorial(resultado.idTrabajador);
  }

  private async cargarHistorial(idTrabajador: number) {
    this.errorHistorial.set('');
    try {
      this.historial.set(await this.api.historialImc(idTrabajador));
    } catch (error) {
      this.errorHistorial.set(mensajeError(error));
    }
  }

  private medidaValida(valor: number) {
    return Number.isFinite(valor) && Math.abs(valor * 100 - Math.round(valor * 100)) < 0.000001;
  }

  private normalizar(texto: string) {
    return texto.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();
  }
}
