import { Component, effect, inject, OnInit, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Api, mensajeError } from './api';
import { AsistenteChat, EstadoAsistente } from './asistente-chat';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, AsistenteChat],
  template: `
    @if (api.sesion(); as sesion) {
      <header class="topbar">
        <a class="brand" routerLink="/trabajadores" aria-label="NutriSalud">
          <span class="brand-mark" aria-hidden="true"></span>
          <span><strong>NutriSalud</strong><small>Salud ocupacional</small></span>
        </a>
        <div class="identity">
          <span><strong>{{ sesion.username }}</strong><small>{{ sesion.rol === 'ADMIN' ? 'Administrador' : 'Médico ocupacional' }}</small></span>
          <button class="secondary" type="button" [disabled]="saliendo()" (click)="salir()">Cerrar sesión</button>
        </div>
      </header>
    }
    <div [class.layout]="api.sesion()">
      @if (api.sesion(); as sesion) {
        <aside class="sidebar">
          <p>Espacio de trabajo</p>
          <nav aria-label="Navegación principal">
            @if (sesion.rol === 'ADMIN') {
            <a routerLink="/trabajadores" routerLinkActive="active" ariaCurrentWhenActive="page">
              <svg class="icono-menu" aria-hidden="true" focusable="false"><use href="iconos-navegacion.svg#trabajadores"/></svg>
              <span>Trabajadores</span>
            </a>

              <a routerLink="/empresas" routerLinkActive="active" ariaCurrentWhenActive="page">
                <svg class="icono-menu" aria-hidden="true" focusable="false"><use href="iconos-navegacion.svg#empresas"/></svg>
                <span>Empresas</span>
              </a>
              <a routerLink="/usuarios" routerLinkActive="active" ariaCurrentWhenActive="page">
                <svg class="icono-menu" aria-hidden="true" focusable="false"><use href="iconos-navegacion.svg#usuarios"/></svg>
                <span>Usuarios</span>
              </a>
              <a routerLink="/asistente" routerLinkActive="active" ariaCurrentWhenActive="page">
                <svg class="icono-menu" aria-hidden="true" focusable="false"><use href="iconos-navegacion.svg#asistente"/></svg>
                <span>Asistente virtual</span>
              </a>
            } @else if (sesion.rol === 'MEDICO') {
              <a routerLink="/historial" routerLinkActive="active" ariaCurrentWhenActive="page">
                <svg class="icono-menu" aria-hidden="true" focusable="false"><use href="iconos-navegacion.svg#historial"/></svg>
                <span>Dashboard e historial</span>
              </a>

              <a routerLink="/imc" routerLinkActive="active" ariaCurrentWhenActive="page">
                <svg class="icono-menu" aria-hidden="true" focusable="false"><use href="iconos-navegacion.svg#imc"/></svg>
                <span>Evaluación IMC</span>
              </a>
              <a routerLink="/salto" routerLinkActive="active" ariaCurrentWhenActive="page">
                <svg class="icono-menu" aria-hidden="true" focusable="false"><use href="iconos-navegacion.svg#salto"/></svg>
                <span>Salto vertical</span>
              </a>
            <a routerLink="/trabajadores" routerLinkActive="active" ariaCurrentWhenActive="page">
              <svg class="icono-menu" aria-hidden="true" focusable="false"><use href="iconos-navegacion.svg#trabajadores"/></svg>
              <span>Trabajadores</span>
            </a>
            }
          </nav>
        </aside>
      }
      <main id="contenido" [class.acceso-publico]="!api.sesion()">
        @if (error()) { <p class="notice error" role="alert">{{ error() }}</p> }
        <router-outlet />
      </main>
    </div>
    @if (api.sesion()?.rol === 'MEDICO') { <app-asistente-chat /> }
  `
})
export class App {
  readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly asistente = inject(EstadoAsistente);
  readonly error = signal('');
  readonly saliendo = signal(false);

  constructor() { effect(() => { if (!this.api.sesion()) this.asistente.cerrar(); }); }

  async salir() {
    this.saliendo.set(true);
    this.error.set('');
    try {
      await this.api.salir();
      this.asistente.cerrar();
      await this.router.navigateByUrl('/login');
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.saliendo.set(false);
    }
  }
}

@Component({
  selector: 'app-inicio',
  imports: [FormsModule],
  templateUrl: './inicio.html',
  styleUrl: './inicio.css'
})
export class Inicio implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly ocupado = signal(false);
  readonly error = signal('');
  readonly mostrarContrasena = signal(false);
  username = '';
  contrasena = '';

  async ngOnInit() {
    const sesion = await this.api.restaurar();
    if (sesion) await this.irAInicio(sesion.rol);
  }

  async entrar(form: NgForm) {
    if (this.ocupado()) return;
    if (form.invalid || !this.username.trim()) {
      this.error.set('Ingresa tu usuario y contraseña.');
      form.form.markAllAsTouched();
      return;
    }
    this.ocupado.set(true);
    this.error.set('');
    try {
      const sesion = await this.api.entrar(this.username.trim(), this.contrasena);
      this.contrasena = '';
      await this.irAInicio(sesion.rol);
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }

  private irAInicio(rol: string) {
    return this.router.navigateByUrl(rol === 'MEDICO' ? '/historial' : '/trabajadores');
  }
}

@Component({
  selector: 'app-asistente',
  imports: [AsistenteChat],
  template: `
    <header class="page-heading"><h1>Asistente virtual</h1><p>Orientación general para utilizar NutriSalud.</p></header>
    <section class="panel">
      <h2>¿Necesitas ayuda?</h2>
      <p>Consulta las preguntas frecuentes sobre trabajadores, evaluaciones e historial.</p>
      <p class="notice">Respuestas de demostración. No ingreses datos personales ni resultados de salud.</p>
      <button type="button" class="primary" (click)="asistente.abrir()">Abrir asistente</button>
    </section>
    <app-asistente-chat />
  `
})
export class Asistente implements OnInit {
  readonly asistente = inject(EstadoAsistente);
  ngOnInit() { this.asistente.abrir(); }
}
