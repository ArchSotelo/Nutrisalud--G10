import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { Api, DatosTrabajador, Empresa, mensajeError, Trabajador } from './api';

const inicial = (): DatosTrabajador => ({
  idEmpresa: null, tipoDocumento: 'DNI', nroDocumento: '', nombres: '', apellidos: '',
  correo: '', fechaNacimiento: null, sexo: null, cargo: null
});

@Component({
  selector: 'app-trabajadores',
  imports: [FormsModule],
  templateUrl: './trabajadores.html'
})
export class Trabajadores implements OnInit {
  private readonly api = inject(Api);
  readonly admin = computed(() => this.api.sesion()?.rol === 'ADMIN');
  readonly empresas = signal<Empresa[]>([]);
  readonly empresasPorId = computed(() => new Map(this.empresas().map(empresa => [empresa.idEmpresa, empresa.razonSocial])));
  readonly cargandoEmpresas = signal(true);
  readonly errorEmpresas = signal('');
  readonly filas = signal<Trabajador[]>([]);
  readonly detalle = signal<Trabajador | null>(null);
  readonly confirmar = signal<Trabajador | null>(null);
  readonly ocupado = signal(false);
  readonly error = signal('');
  readonly aviso = signal('');
  readonly sinResultados = signal('');
  criterio: 'nroDocumento' | 'apellido' = 'nroDocumento';
  termino = '';
  private filtroAplicado: { criterio: 'nroDocumento' | 'apellido'; termino: string } | null = null;
  datos = inicial();
  editando: number | null = null;

  ngOnInit() {
    void this.cargar();
    void this.cargarEmpresas();
  }

  async cargarEmpresas() {
    this.cargandoEmpresas.set(true);
    this.errorEmpresas.set('');
    try {
      this.empresas.set(await this.api.listarEmpresas());
    } catch (error) {
      this.errorEmpresas.set(mensajeError(error));
    } finally {
      this.cargandoEmpresas.set(false);
    }
  }

  cargar() {
    this.termino = '';
    return this.operar(() => this.actualizarLista(null));
  }

  buscar() {
    const termino = this.termino.trim();
    if (!termino) return;
    const filtro = { criterio: this.criterio, termino };
    return this.operar(() => this.actualizarLista(filtro));
  }

  ver(id: number) {
    return this.operar(async () => this.detalle.set(await this.api.consultarTrabajador(id)));
  }

  editar(id: number) {
    return this.operar(async () => {
      const { idTrabajador, estado, correoVerificado, envioAutorizado, ...datos } = await this.api.consultarTrabajador(id);
      this.datos = datos;
      this.editando = idTrabajador;
      this.detalle.set(null);
      document.getElementById('formulario-trabajador')?.scrollIntoView({ block: 'start' });
    });
  }

  cancelar() {
    this.editando = null;
    this.datos = inicial();
  }

  guardar(form: NgForm) {
    if (form.invalid || !this.admin() || this.datos.idEmpresa === null ||
        !this.empresasPorId().has(this.datos.idEmpresa)) return;
    return this.operar(async () => {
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
      await this.api.guardarTrabajador(datos, this.editando);
      this.aviso.set(this.editando === null ? 'Trabajador registrado.' : 'Trabajador actualizado.');
      this.cancelar();
      this.detalle.set(null);
      form.resetForm(this.datos);
      await this.actualizarLista(this.filtroAplicado);
    });
  }

  eliminar() {
    const elegido = this.confirmar();
    if (!elegido || !this.admin()) return;
    return this.operar(async () => {
      await this.api.eliminarTrabajador(elegido.idTrabajador);
      this.confirmar.set(null);
      this.detalle.set(null);
      if (this.editando === elegido.idTrabajador) this.cancelar();
      this.aviso.set('Trabajador eliminado.');
      await this.actualizarLista(this.filtroAplicado);
    });
  }

  private async actualizarLista(filtro: typeof this.filtroAplicado) {
    if (!filtro) {
      this.filas.set(await this.api.listarTrabajadores());
      this.sinResultados.set('');
    } else {
      const resultado = await this.api.buscarTrabajadores(filtro.criterio, filtro.termino);
      this.filas.set(resultado.trabajadores);
      this.sinResultados.set(resultado.mensaje ?? '');
    }
    this.filtroAplicado = filtro;
  }

  private async operar(accion: () => Promise<void>) {
    if (this.ocupado()) return;
    this.ocupado.set(true);
    this.error.set('');
    this.aviso.set('');
    try {
      await accion();
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }
}
