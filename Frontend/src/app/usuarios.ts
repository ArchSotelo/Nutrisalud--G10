import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, mensajeError, RolUsuario, Usuario } from './api';

@Component({
  selector: 'app-usuarios',
  imports: [FormsModule, RouterLink],
  templateUrl: './usuarios.html',
  styleUrls: ['./listado.css', './trabajadores.css', './usuarios-listado.css']
})
export class Usuarios implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly miId = computed(() => this.api.sesion()?.idUsuario);
  readonly cuentas = signal<Usuario[]>([]);
  readonly seleccionado = signal<Usuario | null>(null);
  readonly ocupado = signal(false);
  readonly error = signal('');
  readonly aviso = signal<string>(this.router.currentNavigation()?.extras.state?.['aviso'] ?? '');
  readonly termino = signal('');
  readonly rol = signal<RolUsuario | ''>('');
  readonly estado = signal<'activa' | 'inactiva' | ''>('');
  readonly porPagina = signal(5);
  readonly pagina = signal(1);
  readonly cuentasFiltradas = computed(() => {
    const termino = normalizar(this.termino().trim());
    const rol = this.rol();
    const estado = this.estado();
    return this.cuentas().filter(cuenta => {
      if (rol && cuenta.rol !== rol) return false;
      if (estado && cuenta.estado !== (estado === 'activa')) return false;
      const texto = normalizar([cuenta.username, cuenta.nombres, cuenta.apellidos, cuenta.correo].join(' '));
      return !termino || texto.includes(termino);
    });
  });
  readonly ultimaPagina = computed(() => Math.max(1, Math.ceil(this.cuentasFiltradas().length / this.porPagina())));
  readonly inicio = computed(() => (this.pagina() - 1) * this.porPagina());
  readonly filas = computed(() => this.cuentasFiltradas().slice(this.inicio(), this.inicio() + this.porPagina()));

  ngOnInit() {
    void this.cargar();
  }

  async cargar() {
    if (this.ocupado()) return;
    this.ocupado.set(true);
    this.error.set('');
    try {
      this.cuentas.set(await this.api.listarUsuarios());
      this.pagina.set(Math.min(this.pagina(), this.ultimaPagina()));
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }

  limpiarFiltros(busqueda: HTMLInputElement) {
    this.termino.set('');
    this.rol.set('');
    this.estado.set('');
    this.pagina.set(1);
    busqueda.focus();
  }

  confirmarEliminacion(cuenta: Usuario, dialogo: HTMLDialogElement) {
    if (cuenta.idUsuario === this.miId() || this.ocupado()) return;
    this.seleccionado.set(cuenta);
    dialogo.showModal();
  }

  async eliminar(dialogo: HTMLDialogElement) {
    const cuenta = this.seleccionado();
    if (!cuenta || this.ocupado()) return;
    this.ocupado.set(true);
    this.error.set('');
    this.aviso.set('');
    try {
      await this.api.eliminarUsuario(cuenta.idUsuario);
      this.cuentas.update(cuentas => cuentas.filter(usuario => usuario.idUsuario !== cuenta.idUsuario));
      this.pagina.set(Math.min(this.pagina(), this.ultimaPagina()));
      this.aviso.set('Cuenta eliminada.');
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      dialogo.close();
      this.ocupado.set(false);
    }
  }
}

function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();
}
