import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Api, mensajeError, UsuarioAlta } from './api';

@Component({
  selector: 'app-usuario-formulario',
  imports: [FormsModule, RouterLink],
  templateUrl: './usuario-formulario.html',
  styleUrls: ['./trabajador-formulario.css', './usuario-formulario.css']
})
export class UsuarioFormulario implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly idRuta = inject(ActivatedRoute).snapshot.paramMap.get('id');
  private readonly id = Number(this.idRuta);
  readonly editando = this.idRuta !== null;
  readonly listo = signal(!this.editando);
  readonly ocupado = signal(false);
  readonly error = signal('');
  readonly mostrarContrasena = signal(false);
  datos: UsuarioAlta = {
    nombres: '', apellidos: '', correo: '', username: '', contrasena: '', rol: 'MEDICO', estado: true
  };

  async ngOnInit() {
    if (!this.editando) return;
    if (!Number.isSafeInteger(this.id) || this.id <= 0) {
      this.error.set('El ID de usuario es inválido.');
      return;
    }
    if (this.api.sesion()?.idUsuario === this.id) {
      this.error.set('Tu cuenta debe gestionarse desde otra cuenta administradora.');
      return;
    }
    this.ocupado.set(true);
    try {
      const cuenta = await this.api.consultarUsuario(this.id);
      this.datos = {
        nombres: cuenta.nombres, apellidos: cuenta.apellidos,
        correo: cuenta.correo, username: cuenta.username ?? '', contrasena: '',
        rol: cuenta.rol, estado: cuenta.estado
      };
      this.listo.set(true);
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }

  async guardar(form: NgForm) {
    if (form.invalid || this.ocupado() || !this.listo()) return;
    const datos = {
      nombres: this.datos.nombres.trim(),
      apellidos: this.datos.apellidos.trim(),
      correo: this.datos.correo.trim(),
      username: this.datos.username.trim(),
      rol: this.datos.rol,
      estado: this.datos.estado
    };
    if (!datos.nombres || !datos.apellidos || !datos.username || (!this.editando && !this.datos.contrasena.trim())) {
      this.error.set('Completa los campos obligatorios.');
      return;
    }
    if (!this.editando && new TextEncoder().encode(this.datos.contrasena).length > 72) {
      this.error.set('La contraseña admite como máximo 72 bytes.');
      return;
    }

    this.ocupado.set(true);
    this.error.set('');
    try {
      if (this.editando) await this.api.editarUsuario(this.id, datos);
      else await this.api.crearUsuario({ ...datos, contrasena: this.datos.contrasena });
      this.datos.contrasena = '';
      await this.router.navigate(['/usuarios'], { state: { aviso: this.editando ? 'Cuenta actualizada.' : 'Cuenta creada.' } });
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }
}
