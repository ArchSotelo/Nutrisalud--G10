import { HttpErrorResponse, provideHttpClient, withInterceptors, withXsrfConfiguration } from '@angular/common/http';
import { inject, provideZonelessChangeDetection } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';
import { provideRouter, Router, Routes } from '@angular/router';
import { tap } from 'rxjs';
import { Api } from './app/api';
import { App, Inicio, Asistente } from './app/app';
import { Trabajadores } from './app/trabajadores';
import { Evaluaciones } from './app/evaluaciones';
import { Historial } from './app/historial';
import { Usuarios } from './app/usuarios';
import { UsuarioFormulario } from './app/usuario-formulario';

const rutas: Routes = [
  { path: 'login', component: Inicio, title: 'Iniciar sesión · NutriSalud' },
  {
    path: '',
    canActivateChild: [async (ruta) => {
      const api = inject(Api);
      const router = inject(Router);
      const sesion = await api.restaurar();
      if (!sesion) return router.createUrlTree(['/login']);
      return ruta.data['rol'] && sesion.rol !== ruta.data['rol']
        ? router.createUrlTree(['/trabajadores']) : true;
    }],
    children: [
      { path: 'trabajadores', component: Trabajadores, title: 'Trabajadores · NutriSalud' },
      { path: 'usuarios/nuevo', component: UsuarioFormulario, data: { rol: 'ADMIN' }, title: 'Crear usuario · NutriSalud' },
      { path: 'usuarios/:id/editar', component: UsuarioFormulario, data: { rol: 'ADMIN' }, title: 'Editar usuario · NutriSalud' },
      { path: 'usuarios', component: Usuarios, data: { rol: 'ADMIN' }, title: 'Usuarios · NutriSalud' },
      { path: 'imc', component: Evaluaciones, data: { rol: 'MEDICO', tipo: 'imc' }, title: 'Evaluación IMC · NutriSalud' },
      { path: 'salto', component: Evaluaciones, data: { rol: 'MEDICO', tipo: 'salto' }, title: 'Salto vertical · NutriSalud' },
      { path: 'historial', component: Historial, data: { rol: 'MEDICO' }, title: 'Dashboard e historial · NutriSalud' },
      { path: 'asistente', component: Asistente, data: { rol: 'MEDICO' }, title: 'Asistente virtual · NutriSalud' },
      { path: '', pathMatch: 'full', redirectTo: 'trabajadores' }
    ]
  },
  { path: '**', redirectTo: 'trabajadores' }
];

bootstrapApplication(App, {
  providers: [
    provideZonelessChangeDetection(),
    provideRouter(rutas),
    provideHttpClient(
      withXsrfConfiguration({ cookieName: 'XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' }),
      withInterceptors([(request, next) => {
        const api = inject(Api);
        const router = inject(Router);
        return next(request).pipe(tap({ error: (error: unknown) => {
          if (error instanceof HttpErrorResponse && error.status === 401 &&
              request.url.startsWith('/api/') && request.url !== '/api/auth/login' && api.sesion()) {
            api.sesion.set(null);
            void router.navigateByUrl('/login');
          }
        } }));
      }])
    )
  ]
}).catch(error => console.error(error));
