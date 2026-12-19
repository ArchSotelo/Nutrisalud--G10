import { Component, computed, ElementRef, Injectable, inject, OnDestroy, signal, ViewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api } from './api';
import { buscarTema, TEMAS_ASISTENTE, RolAsistente } from './asistente-preguntas';

@Injectable({ providedIn: 'root' })
export class EstadoAsistente {
  readonly abierto = signal(false);
  abrir() { this.abierto.set(true); }
  cerrar() { this.abierto.set(false); }
}

type Mensaje = { autor: 'medico' | 'asistente'; texto: string; ruta?: string; enlace?: string };

@Component({
  selector: 'app-asistente-chat',
  imports: [FormsModule, RouterLink],
  templateUrl: './asistente-chat.html',
  styleUrl: './asistente-chat.css'
})
export class AsistenteChat implements OnDestroy {
  @ViewChild('conversacion') private conversacion?: ElementRef<HTMLElement>;
  private temporizador?: ReturnType<typeof setTimeout>;
  readonly estado = inject(EstadoAsistente);
  readonly api = inject(Api);
  readonly rol = computed<RolAsistente>(() => this.api.sesion()?.rol === 'ADMIN' ? 'ADMIN' : 'MEDICO');
  readonly temas = computed(() => TEMAS_ASISTENTE.filter(tema => tema.roles.includes(this.rol())));
  readonly paginaSugerencias = signal(0);
  readonly totalPaginasSugerencias = computed(() => Math.max(1, Math.ceil(this.temas().length / 5)));
  readonly sugerencias = computed(() => this.temas().slice(this.paginaSugerencias() * 5, this.paginaSugerencias() * 5 + 5));
  readonly mensajes = signal<Mensaje[]>([]);
  readonly escribiendo = signal(false);
  texto = '';

  enviar(texto: string) {
    const pregunta = texto.trim();
    if (!pregunta || pregunta.length > 500 || this.escribiendo()) return;
    const tema = buscarTema(pregunta, this.rol());
    const respuesta: Mensaje = tema
      ? { autor: 'asistente', texto: tema.respuesta, ruta: tema.ruta, enlace: tema.enlace }
      : { autor: 'asistente', texto: this.rol() === 'ADMIN'
          ? 'No encontré una respuesta. Prueba con una pregunta sugerida sobre trabajadores, empresas o usuarios.'
          : 'No encontré una respuesta. Prueba con una pregunta sugerida sobre trabajadores, IMC, salto, historial o correo.' };
    this.mensajes.update(mensajes => [...mensajes, { autor: 'medico', texto: pregunta }]);
    this.escribiendo.set(true);
    this.texto = '';
    setTimeout(() => {
      const contenedor = this.conversacion?.nativeElement;
      if (contenedor) contenedor.scrollTop = contenedor.scrollHeight;
    });
    this.temporizador = setTimeout(() => {
      this.mensajes.update(mensajes => [...mensajes, respuesta]);
      this.escribiendo.set(false);
      setTimeout(() => {
        const contenedor = this.conversacion?.nativeElement;
        const respuestas = contenedor?.querySelectorAll<HTMLElement>('.mensaje.asistente');
        const ultimaRespuesta = respuestas?.item(respuestas.length - 1);
        if (contenedor && ultimaRespuesta) {
          contenedor.scrollTop += ultimaRespuesta.getBoundingClientRect().top - contenedor.getBoundingClientRect().top - 12;
        }
      });
    }, 1500);
  }

  cambiarPaginaSugerencias() {
    this.paginaSugerencias.update(pagina => (pagina + 1) % this.totalPaginasSugerencias());
  }

  ngOnDestroy() { if (this.temporizador) clearTimeout(this.temporizador); }
}
