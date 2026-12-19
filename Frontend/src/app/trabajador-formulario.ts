import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Api, DatosTrabajador, Empresa, mensajeError } from './api';

@Component({
  selector: 'app-trabajador-formulario',
  imports: [FormsModule, RouterLink],
  templateUrl: './trabajador-formulario.html',
  styleUrl: './trabajador-formulario.css'
})
export class TrabajadorFormulario implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly idRuta = inject(ActivatedRoute).snapshot.paramMap.get('id');
  private readonly id = this.idRuta === null ? null : Number(this.idRuta);
  private readonly empresas = signal<Empresa[]>([]);
  private readonly idEmpresaOriginal = signal<number | null>(null);
  readonly editando = this.id !== null;
  readonly listo = signal(!this.editando);
  readonly ocupado = signal(false);
  readonly error = signal('');
  readonly cargandoEmpresas = signal(true);
  readonly errorEmpresas = signal('');
  readonly busquedaEmpresa = signal('');
  readonly listaEmpresasAbierta = signal(false);
  readonly empresaActiva = signal(-1);
  readonly empresasDisponibles = computed(() => this.empresas().filter(
    empresa => empresa.estado || empresa.idEmpresa === this.idEmpresaOriginal()
  ));
  readonly empresasFiltradas = computed(() => {
    const termino = this.normalizar(this.busquedaEmpresa().trim());
    return this.empresasDisponibles().filter(empresa => !termino ||
      this.normalizar(empresa.razonSocial).includes(termino) || empresa.ruc.includes(termino));
  });

  datos: DatosTrabajador = {
    idEmpresa: null, tipoDocumento: 'DNI', nroDocumento: '', nombres: '', apellidos: '',
    correo: '', fechaNacimiento: null, sexo: null, cargo: null
  };

  async ngOnInit() {
    if (this.id !== null && (!Number.isSafeInteger(this.id) || this.id <= 0)) {
      this.error.set('El ID del trabajador es inválido.');
      return;
    }

    void this.cargarEmpresas();
    if (this.id === null) return;

    this.ocupado.set(true);
    try {
      const { idTrabajador, estado, correoVerificado, envioAutorizado, ...datos } =
        await this.api.consultarTrabajador(this.id);
      this.datos = datos;
      this.idEmpresaOriginal.set(datos.idEmpresa);
      this.mostrarEmpresaSeleccionada();
      this.listo.set(true);
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }

  async cargarEmpresas() {
    this.cargandoEmpresas.set(true);
    this.errorEmpresas.set('');
    try {
      this.empresas.set(await this.api.listarEmpresas());
      this.mostrarEmpresaSeleccionada();
    } catch (error) {
      this.errorEmpresas.set(mensajeError(error));
    } finally {
      this.cargandoEmpresas.set(false);
    }
  }

  private normalizar(texto: string) {
    return texto.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();
  }

  private mostrarEmpresaSeleccionada() {
    const seleccionada = this.empresasDisponibles().find(empresa => empresa.idEmpresa === this.datos.idEmpresa);
    if (seleccionada) this.busquedaEmpresa.set(this.etiquetaEmpresa(seleccionada));
  }

  etiquetaEmpresa(empresa: Empresa) {
    return `${empresa.razonSocial} · RUC ${empresa.ruc}${empresa.estado ? '' : ' (empresa actual, inactiva)'}`;
  }

  buscarEmpresa(valor: string) {
    this.busquedaEmpresa.set(valor);
    this.datos.idEmpresa = null;
    this.empresaActiva.set(-1);
    this.listaEmpresasAbierta.set(true);
  }

  seleccionarEmpresa(empresa: Empresa) {
    this.datos.idEmpresa = empresa.idEmpresa;
    this.busquedaEmpresa.set(this.etiquetaEmpresa(empresa));
    this.listaEmpresasAbierta.set(false);
    this.empresaActiva.set(-1);
  }

  abrirEmpresas() {
    if (this.datos.idEmpresa !== null) this.busquedaEmpresa.set('');
    this.empresaActiva.set(-1);
    this.listaEmpresasAbierta.set(true);
  }

  cerrarEmpresas() {
    this.listaEmpresasAbierta.set(false);
    this.empresaActiva.set(-1);
    this.mostrarEmpresaSeleccionada();
  }

  tecladoEmpresa(evento: KeyboardEvent) {
    if (evento.key === 'Escape') { this.cerrarEmpresas(); evento.preventDefault(); return; }
    if (evento.key === 'ArrowDown' || evento.key === 'ArrowUp') {
      evento.preventDefault();
      if (!this.listaEmpresasAbierta()) this.abrirEmpresas();
      const total = this.empresasFiltradas().length;
      if (total) {
        this.empresaActiva.update(i => evento.key === 'ArrowDown' ? Math.min(i + 1, total - 1) : (i <= 0 ? total - 1 : i - 1));
        const indice = this.empresaActiva();
        setTimeout(() => document.getElementById('empresa-opcion-' + indice)?.scrollIntoView({ block: 'nearest' }));
      }
    } else if (evento.key === 'Enter' && this.listaEmpresasAbierta()) {
      evento.preventDefault();
      const empresa = this.empresasFiltradas()[this.empresaActiva()];
      if (empresa) this.seleccionarEmpresa(empresa);
    }
  }

  empresaValida() {
    return this.empresasDisponibles().some(empresa => empresa.idEmpresa === this.datos.idEmpresa);
  }

  async guardar(form: NgForm) {
    if (form.invalid || this.ocupado() || !this.listo() || this.cargandoEmpresas() || !this.empresaValida()) return;
    const datos = {
      ...this.datos,
      nroDocumento: this.datos.nroDocumento.trim(),
      nombres: this.datos.nombres.trim(),
      apellidos: this.datos.apellidos.trim(),
      correo: this.datos.correo.trim(),
      fechaNacimiento: this.datos.fechaNacimiento || null,
      sexo: this.datos.sexo?.trim() || null,
      cargo: this.datos.cargo?.trim() || null
    };
    if (!datos.nombres || !datos.apellidos) {
      this.error.set('Ingresa nombres y apellidos.');
      return;
    }

    this.ocupado.set(true);
    this.error.set('');
    try {
      await this.api.guardarTrabajador(datos, this.id);
      await this.router.navigate(['/trabajadores'], {
        state: { aviso: this.editando ? 'Trabajador actualizado.' : 'Trabajador registrado.' }
      });
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }
}
