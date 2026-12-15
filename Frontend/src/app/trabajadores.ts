import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, Empresa, mensajeError, Trabajador } from './api';

@Component({
  selector: 'app-trabajadores',
  imports: [FormsModule, RouterLink],
  templateUrl: './trabajadores.html',
  styleUrls: ['./listado.css', './trabajadores.css']
})
export class Trabajadores implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly admin = computed(() => this.api.sesion()?.rol === 'ADMIN');
  readonly empresas = signal<Empresa[]>([]);
  readonly empresasPorId = computed(() => new Map(this.empresas().map(empresa => [empresa.idEmpresa, empresa.razonSocial])));
  readonly errorEmpresas = signal('');
  private readonly trabajadores = signal<Trabajador[]>([]);
  readonly detalle = signal<Trabajador | null>(null);
  readonly errorCorreo = signal('');
  readonly avisoCorreo = signal('');
  readonly procesandoCorreo = signal(false);
  readonly accionCorreo = signal<'verificar' | 'autorizar' | 'retirar' | null>(null);
  readonly seleccionado = signal<Trabajador | null>(null);
  readonly ocupado = signal(false);
  readonly error = signal('');
  readonly aviso = signal<string>(this.router.currentNavigation()?.extras.state?.['aviso'] ?? '');
  readonly total = computed(() => this.trabajadores().length);
  readonly termino = signal('');
  readonly filtroEmpresa = signal<number | null>(null);
  readonly filtroEstado = signal<'activo' | 'inactivo' | ''>('');
  readonly porPagina = signal(5);
  readonly pagina = signal(1);
  readonly filtrosActivos = computed(() =>
    Boolean(this.termino().trim() || this.filtroEmpresa() !== null || this.filtroEstado()));
  readonly trabajadoresFiltrados = computed(() => {
    const empresa = this.filtroEmpresa();
    const estado = this.filtroEstado();
    const termino = normalizar(this.termino().trim());
    return this.trabajadores().filter(trabajador =>
      (empresa === null || trabajador.idEmpresa === empresa) &&
      (!estado || trabajador.estado === (estado === 'activo')) &&
      (!termino || normalizar(trabajador.apellidos).includes(termino) ||
        normalizar(trabajador.tipoDocumento + ' ' + trabajador.nroDocumento).includes(termino))
    );
  });
  readonly ultimaPagina = computed(() => Math.max(1, Math.ceil(this.trabajadoresFiltrados().length / this.porPagina())));
  readonly inicio = computed(() => (this.pagina() - 1) * this.porPagina());
  readonly filas = computed(() => this.trabajadoresFiltrados().slice(this.inicio(), this.inicio() + this.porPagina()));
  ngOnInit() {
    void this.operar(async () => this.trabajadores.set(await this.api.listarTrabajadores()));
    void this.cargarEmpresas();
  }

  private async cargarEmpresas() {
    try {
      this.empresas.set(await this.api.listarEmpresas());
    } catch (error) {
      this.errorEmpresas.set('No se pudo cargar el catálogo de empresas. ' + mensajeError(error));
    }
  }

  limpiarFiltros(busqueda: HTMLInputElement) {
    this.termino.set('');
    this.filtroEmpresa.set(null);
    this.filtroEstado.set('');
    this.pagina.set(1);
    busqueda.focus();
  }

  ver(id: number, dialogo: HTMLDialogElement) {
    return this.operar(async () => {
      this.errorCorreo.set(''); this.avisoCorreo.set('');
      this.detalle.set(await this.api.consultarTrabajador(id));
      dialogo.showModal();
    });
  }

  confirmarCambioCorreo(accion: 'verificar' | 'autorizar' | 'retirar', dialogo: HTMLDialogElement) {
    if (!this.detalle() || this.procesandoCorreo()) return;
    this.errorCorreo.set(''); this.avisoCorreo.set(''); this.accionCorreo.set(accion);
    dialogo.showModal();
  }

  async actualizarCorreo(dialogo: HTMLDialogElement) {
    const trabajador = this.detalle();
    const accion = this.accionCorreo();
    if (!trabajador || !accion || this.procesandoCorreo()) return;
    this.procesandoCorreo.set(true); this.errorCorreo.set(''); this.avisoCorreo.set('');
    try {
      const actualizado = accion === 'verificar'
        ? await this.api.verificarCorreoTrabajador(trabajador.idTrabajador, trabajador.correo)
        : await this.api.autorizarCorreoTrabajador(trabajador.idTrabajador, trabajador.correo, accion === 'autorizar');
      this.detalle.set(actualizado);
      this.trabajadores.update(filas => filas.map(fila => fila.idTrabajador === actualizado.idTrabajador ? actualizado : fila));
      this.avisoCorreo.set(accion === 'verificar' ? 'Correo marcado como verificado.' : accion === 'autorizar' ? 'Autorización registrada.' : 'Autorización retirada.');
      dialogo.close();
    } catch (error) { this.errorCorreo.set(mensajeError(error)); }
    finally { this.procesandoCorreo.set(false); }
  }

  confirmarEliminacion(trabajador: Trabajador, dialogo: HTMLDialogElement) {
    if (!this.admin() || this.ocupado()) return;
    this.seleccionado.set(trabajador);
    dialogo.showModal();
  }

  async eliminar(dialogo: HTMLDialogElement) {
    const trabajador = this.seleccionado();
    if (!trabajador || !this.admin() || this.ocupado()) return;
    this.aviso.set('');
    await this.operar(async () => {
      const id = trabajador.idTrabajador;
      await this.api.eliminarTrabajador(id);
      this.trabajadores.update(filas => filas.filter(fila => fila.idTrabajador !== id));
      this.pagina.set(Math.min(this.pagina(), this.ultimaPagina()));
      if (this.detalle()?.idTrabajador === id) this.detalle.set(null);
      this.aviso.set('Trabajador eliminado.');
    });
    dialogo.close();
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

function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();
}
