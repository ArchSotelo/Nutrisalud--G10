import { Component, inject, input, OnChanges, signal, SimpleChanges } from '@angular/core';
import { Api, mensajeError, NotificacionEvaluacion, TipoEvaluacionCorreo } from './api';

@Component({
  selector: 'app-correo-evaluacion',
  templateUrl: './correo-evaluacion.html',
  styleUrl: './correo-evaluacion.css'
})
export class CorreoEvaluacion implements OnChanges {
  private readonly api = inject(Api);

  readonly tipo = input.required<TipoEvaluacionCorreo>();
  readonly id = input.required<number>();
  readonly trabajador = input.required<{ nombres: string; apellidos: string }>();
  readonly ocupado = input(false);
  readonly notificacion = signal<NotificacionEvaluacion | null>(null);
  readonly error = signal('');
  readonly enviando = signal(false);

  ngOnChanges(cambios: SimpleChanges) {
    if (cambios['tipo'] || cambios['id']) void this.cargar();
  }

  async cargar() {
    const tipo = this.tipo();
    const id = this.id();
    this.notificacion.set(null);
    this.error.set('');
    try {
      const estado = await this.api.consultarNotificacionEvaluacion(tipo, id);
      if (this.tipo() === tipo && this.id() === id) this.notificacion.set(estado);
    } catch (error) {
      if (this.tipo() === tipo && this.id() === id) this.error.set(mensajeError(error));
    }
  }

  async confirmar(destinatario: string, dialogo: HTMLDialogElement) {
    if (this.enviando()) return;
    const tipo = this.tipo();
    const id = this.id();
    this.enviando.set(true);
    try {
      const estado = await this.api.confirmarCorreoEvaluacion(tipo, id, destinatario);
      if (this.tipo() === tipo && this.id() === id) this.notificacion.set(estado);
    } catch (error) {
      if (this.tipo() === tipo && this.id() === id) {
        this.notificacion.set(null);
        this.error.set('No se pudo confirmar el envío. ' + mensajeError(error));
      }
    } finally {
      this.enviando.set(false);
      dialogo.close();
    }
  }
}
