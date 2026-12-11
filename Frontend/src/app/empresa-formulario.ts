import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Api, DatosEmpresa, mensajeError } from './api';

@Component({
  selector: 'app-empresa-formulario',
  imports: [FormsModule, RouterLink],
  templateUrl: './empresa-formulario.html',
  styleUrl: './trabajador-formulario.css'
})
export class EmpresaFormulario implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly idRuta = inject(ActivatedRoute).snapshot.paramMap.get('id');
  private readonly id = Number(this.idRuta);
  readonly editando = this.idRuta !== null;
  readonly listo = signal(!this.editando);
  readonly ocupado = signal(false);
  readonly error = signal('');
  datos: DatosEmpresa = { razonSocial: '', ruc: '', sector: '', direccion: '', telefono: '', estado: true };

  async ngOnInit() {
    if (!this.editando) return;
    if (!Number.isSafeInteger(this.id) || this.id <= 0) {
      this.error.set('El ID de empresa es inválido.');
      return;
    }

    this.ocupado.set(true);
    try {
      const { razonSocial, ruc, sector, direccion, telefono, estado } = await this.api.consultarEmpresa(this.id);
      this.datos = { razonSocial, ruc, sector, direccion, telefono, estado };
      this.listo.set(true);
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }

  async guardar(form: NgForm) {
    if (form.invalid || this.ocupado() || !this.listo()) return;
    const datos = { ...this.datos, razonSocial: this.datos.razonSocial.trim() };
    if (!datos.razonSocial) {
      this.error.set('Ingresa la razón social.');
      return;
    }

    this.ocupado.set(true);
    this.error.set('');
    try {
      if (this.editando) await this.api.editarEmpresa(this.id, datos);
      else await this.api.crearEmpresa(datos);
      await this.router.navigate(['/empresas'], {
        state: { aviso: this.editando ? 'Empresa actualizada.' : 'Empresa creada.' }
      });
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }
}
