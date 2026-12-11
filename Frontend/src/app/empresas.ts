import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, EmpresaDetalle, mensajeError } from './api';

@Component({
  selector: 'app-empresas',
  imports: [FormsModule, RouterLink],
  templateUrl: './empresas.html',
  styleUrls: ['./listado.css', './trabajadores.css']
})
export class Empresas implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly empresas = signal<EmpresaDetalle[]>([]);
  readonly seleccionado = signal<EmpresaDetalle | null>(null);
  readonly ocupado = signal(false);
  readonly error = signal('');
  readonly aviso = signal<string>(this.router.currentNavigation()?.extras.state?.['aviso'] ?? '');
  readonly termino = signal('');
  readonly estado = signal<'activa' | 'inactiva' | ''>('');
  readonly porPagina = signal(5);
  readonly pagina = signal(1);
  readonly empresasFiltradas = computed(() => {
    const termino = normalizar(this.termino().trim());
    const estado = this.estado();
    return this.empresas().filter(empresa => {
      if (estado && empresa.estado !== (estado === 'activa')) return false;
      const texto = normalizar([empresa.razonSocial, empresa.ruc, empresa.sector].join(' '));
      return !termino || texto.includes(termino);
    });
  });
  readonly ultimaPagina = computed(() => Math.max(1, Math.ceil(this.empresasFiltradas().length / this.porPagina())));
  readonly inicio = computed(() => (this.pagina() - 1) * this.porPagina());
  readonly filas = computed(() => this.empresasFiltradas().slice(this.inicio(), this.inicio() + this.porPagina()));

  ngOnInit() {
    void this.cargar();
  }

  async cargar() {
    if (this.ocupado()) return;
    this.ocupado.set(true);
    this.error.set('');
    try {
      this.empresas.set(await this.api.listarGestionEmpresas());
      this.pagina.set(Math.min(this.pagina(), this.ultimaPagina()));
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }

  iniciales(razonSocial: string) {
    return razonSocial.trim().split(/\s+/).slice(0, 2).map(palabra => palabra.charAt(0)).join('');
  }

  limpiarFiltros(busqueda: HTMLInputElement) {
    this.termino.set('');
    this.estado.set('');
    this.pagina.set(1);
    busqueda.focus();
  }

  confirmarEliminacion(empresa: EmpresaDetalle, dialogo: HTMLDialogElement) {
    if (this.ocupado()) return;
    this.seleccionado.set(empresa);
    dialogo.showModal();
  }

  async eliminar(dialogo: HTMLDialogElement) {
    const empresa = this.seleccionado();
    if (!empresa || this.ocupado()) return;
    this.ocupado.set(true);
    this.error.set('');
    this.aviso.set('');
    try {
      await this.api.eliminarEmpresa(empresa.idEmpresa);
      this.empresas.update(empresas => empresas.filter(fila => fila.idEmpresa !== empresa.idEmpresa));
      this.pagina.set(Math.min(this.pagina(), this.ultimaPagina()));
      this.aviso.set('Empresa eliminada.');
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
