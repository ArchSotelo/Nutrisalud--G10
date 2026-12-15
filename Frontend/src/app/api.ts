import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export type RolUsuario = 'ADMIN' | 'MEDICO';

export interface Sesion {
  idUsuario: number;
  username: string;
  correo: string;
  rol: RolUsuario;
}

export interface AccesoUsuario {
  rol: RolUsuario;
  estado: boolean;
}

export interface Usuario extends AccesoUsuario {
  idUsuario: number;
  nombres: string;
  apellidos: string;
  correo: string;
  username: string | null;
}

export interface UsuarioAlta extends AccesoUsuario {
  nombres: string;
  apellidos: string;
  correo: string;
  username: string;
  contrasena: string;
}

export type UsuarioEdicion = Omit<UsuarioAlta, 'contrasena'>;

export interface Empresa {
  idEmpresa: number;
  razonSocial: string;
  ruc: string;
  estado: boolean;
}

export interface DatosEmpresa {
  razonSocial: string;
  ruc: string;
  sector: string | null;
  direccion: string | null;
  telefono: string | null;
  estado: boolean;
}

export interface EmpresaDetalle extends Empresa, DatosEmpresa {}

export interface DatosTrabajador {
  idEmpresa: number | null;
  tipoDocumento: 'DNI' | 'CE' | 'PASAPORTE';
  nroDocumento: string;
  nombres: string;
  apellidos: string;
  correo: string;
  fechaNacimiento: string | null;
  sexo: string | null;
  cargo: string | null;
}

export interface Trabajador extends DatosTrabajador {
  idTrabajador: number;
  idEmpresa: number;
  estado: boolean;
  correoVerificado: boolean;
  envioAutorizado: boolean;
}

export interface IdentificacionTrabajador {
  nombres: string;
  apellidos: string;
  tipoDocumento: DatosTrabajador['tipoDocumento'];
  nroDocumento: string;
}

export interface TrabajadorSugerido extends IdentificacionTrabajador {
  idTrabajador: number;
  idEmpresa: number;
  empresa: string;
}

export interface SugerenciasTrabajadores {
  trabajadores: TrabajadorSugerido[];
  pagina: number;
  totalPaginas: number;
  totalTrabajadores: number;
}

export function documentoTrabajador(trabajador: IdentificacionTrabajador) {
  return `${trabajador.tipoDocumento} ${trabajador.nroDocumento}`;
}

interface Evaluacion {
  idTrabajador: number;
  idUsuario: number;
  fechaEvaluacion: string;
  observaciones: string | null;
  trabajador: IdentificacionTrabajador;
}

export interface Imc extends Evaluacion {
  idImc: number;
  pesoKg: number;
  tallaM: number;
  imc: number;
  clasificacion: 'BAJO_PESO' | 'NORMAL' | 'SOBREPESO' | 'OBESIDAD';
}

export interface Salto extends Evaluacion {
  idSalto: number;
  masaKg: number;
  alcancePieCm: number;
  alcanceSaltoCm: number;
  alturaSaltoCm: number;
  indicadorRendimiento: number;
  unidadAlturaSalto: string;
  unidadIndicadorRendimiento: string;
}

export type TipoEvaluacionCorreo = 'imc' | 'salto-vertical';

export interface NotificacionEvaluacion {
  estado: 'PENDIENTE' | 'ENVIADO' | 'FALLIDO' | 'OMITIDO' | 'POR_VERIFICAR';
  destinatario: string;
  puedeEnviar: boolean;
  mensaje: string;
  intentos: number;
}

export interface FiltrosDashboard {
  idEmpresa: number | null;
  idTrabajador: number | null;
  tipo: 'AMBAS' | 'IMC' | 'SALTO_VERTICAL';
  desde: string | null;
  hasta: string | null;
}

export interface DashboardEvaluaciones extends FiltrosDashboard {
  totalEvaluaciones: number;
  totalTrabajadores: number;
  promedioUltimoResultado: number | null;
  evaluaciones: (Imc | Salto)[];
}

export const clasificaciones: Record<Imc['clasificacion'], string> = {
  BAJO_PESO: 'Bajo peso', NORMAL: 'Normal', SOBREPESO: 'Sobrepeso', OBESIDAD: 'Obesidad'
};

export function mensajeError(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) return 'No se pudo completar la operación.';
  if (error.status === 0 || error.status >= 500) return 'No se pudo conectar con NutriSalud. Comprueba que el backend esté en ejecución.';
  const errores = error.error?.errores as { campo: string; mensaje: string }[] | undefined;
  return errores?.length
    ? errores.map(({ campo, mensaje }) => campo + ' ' + mensaje).join('. ')
    : error.error?.detail || (error.status === 403 ? 'No tienes permiso para realizar esta operación.' : 'No se pudo completar la operación.');
}

@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);
  readonly sesion = signal<Sesion | null>(null);
  private verificada = false;

  async restaurar(): Promise<Sesion | null> {
    if (!this.verificada) {
      try {
        this.sesion.set(await firstValueFrom(this.http.get<Sesion>('/api/auth/me')));
      } catch {
        this.sesion.set(null);
      }
      this.verificada = true;
    }
    return this.sesion();
  }

  async entrar(username: string, contrasena: string): Promise<Sesion> {
    await this.csrf();
    const formulario = new URLSearchParams({ username, contrasena });
    const sesion = await firstValueFrom(this.http.post<Sesion>('/api/auth/login', formulario.toString(), {
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' }
    }));
    this.verificada = true;
    this.sesion.set(sesion);
    return sesion;
  }

  async salir(): Promise<void> {
    await this.csrf();
    await firstValueFrom(this.http.post<void>('/api/auth/logout', null));
    this.sesion.set(null);
  }

  private csrf() {
    return firstValueFrom(this.http.get<void>('/api/auth/csrf'));
  }

  listarEmpresas() {
    return firstValueFrom(this.http.get<Empresa[]>('/api/empresas'));
  }

  listarGestionEmpresas() {
    return firstValueFrom(this.http.get<EmpresaDetalle[]>('/api/empresas/gestion'));
  }

  consultarEmpresa(id: number) {
    return firstValueFrom(this.http.get<EmpresaDetalle>('/api/empresas/' + id));
  }

  async crearEmpresa(datos: DatosEmpresa) {
    await this.csrf();
    return firstValueFrom(this.http.post<EmpresaDetalle>('/api/empresas', datos));
  }

  async editarEmpresa(id: number, datos: DatosEmpresa) {
    await this.csrf();
    return firstValueFrom(this.http.put<EmpresaDetalle>('/api/empresas/' + id, datos));
  }

  async eliminarEmpresa(id: number) {
    await this.csrf();
    await firstValueFrom(this.http.delete<void>('/api/empresas/' + id));
  }

  listarUsuarios() {
    return firstValueFrom(this.http.get<Usuario[]>('/api/usuarios'));
  }

  consultarUsuario(id: number) {
    return firstValueFrom(this.http.get<Usuario>('/api/usuarios/' + id));
  }

  async crearUsuario(datos: UsuarioAlta) {
    await this.csrf();
    return firstValueFrom(this.http.post<Usuario>('/api/usuarios', datos));
  }

  async editarUsuario(id: number, datos: UsuarioEdicion) {
    await this.csrf();
    return firstValueFrom(this.http.put<Usuario>('/api/usuarios/' + id, datos));
  }

  async eliminarUsuario(id: number) {
    await this.csrf();
    await firstValueFrom(this.http.delete<void>('/api/usuarios/' + id));
  }

  async verificarCorreoTrabajador(id: number, correo: string) {
    await this.csrf();
    return firstValueFrom(this.http.post<Trabajador>('/api/trabajadores/' + id + '/correo/verificacion', { correo }));
  }

  async autorizarCorreoTrabajador(id: number, correo: string, autorizado: boolean) {
    await this.csrf();
    return firstValueFrom(this.http.put<Trabajador>('/api/trabajadores/' + id + '/correo/autorizacion', { correo, autorizado }));
  }

  listarTrabajadores() {
    return firstValueFrom(this.http.get<Trabajador[]>('/api/trabajadores'));
  }

  sugerirTrabajadores(termino: string, pagina: number, idEmpresa: number | null) {
    return this.http.get<SugerenciasTrabajadores>('/api/trabajadores/sugerencias', {
      params: { termino, pagina, ...(idEmpresa !== null && { idEmpresa }) }
    });
  }

  consultarTrabajador(id: number) {
    return firstValueFrom(this.http.get<Trabajador>('/api/trabajadores/' + id));
  }

  async guardarTrabajador(datos: DatosTrabajador, id: number | null) {
    await this.csrf();
    const endpoint = '/api/trabajadores';
    return firstValueFrom(id === null
      ? this.http.post<Trabajador>(endpoint, datos)
      : this.http.put<Trabajador>(endpoint + '/' + id, datos));
  }

  async eliminarTrabajador(id: number) {
    await this.csrf();
    await firstValueFrom(this.http.delete<void>('/api/trabajadores/' + id));
  }

  async registrarImc(datos: { idTrabajador: number; pesoKg: number; tallaM: number; observaciones: string | null }) {
    await this.csrf();
    return firstValueFrom(this.http.post<Imc>('/api/evaluaciones-imc', datos));
  }

  listarImcRecientes() {
    return firstValueFrom(this.http.get<Imc[]>('/api/evaluaciones-imc/recientes'));
  }

  consultarImc(id: number) {
    return firstValueFrom(this.http.get<Imc>('/api/evaluaciones-imc/' + id));
  }

  historialImc(idTrabajador: number) {
    return firstValueFrom(this.http.get<Imc[]>('/api/evaluaciones-imc/trabajador/' + idTrabajador));
  }

  async registrarSalto(datos: {
    idTrabajador: number; masaKg: number; alcancePieCm: number; alcanceSaltoCm: number; observaciones: string | null;
  }) {
    await this.csrf();
    return firstValueFrom(this.http.post<Salto>('/api/evaluaciones-salto-vertical', datos));
  }

  listarSaltosRecientes() {
    return firstValueFrom(this.http.get<Salto[]>('/api/evaluaciones-salto-vertical/recientes'));
  }

  consultarSalto(id: number) {
    return firstValueFrom(this.http.get<Salto>('/api/evaluaciones-salto-vertical/' + id));
  }

  consultarNotificacionEvaluacion(tipo: TipoEvaluacionCorreo, id: number) {
    return firstValueFrom(this.http.get<NotificacionEvaluacion>(`/api/evaluaciones-${tipo}/${id}/notificacion`));
  }

  async confirmarCorreoEvaluacion(tipo: TipoEvaluacionCorreo, id: number, destinatario: string) {
    await this.csrf();
    return firstValueFrom(this.http.post<NotificacionEvaluacion>(
      `/api/evaluaciones-${tipo}/${id}/notificacion`, { destinatario }));
  }

  historialSalto(idTrabajador: number) {
    return firstValueFrom(this.http.get<Salto[]>('/api/evaluaciones-salto-vertical/trabajador/' + idTrabajador));
  }

  filtrarEvaluaciones({ idEmpresa, idTrabajador, tipo, desde, hasta }: FiltrosDashboard) {
    return firstValueFrom(this.http.get<DashboardEvaluaciones>('/api/dashboard/evaluaciones', {
      params: {
        tipo,
        ...(idEmpresa !== null && { idEmpresa }),
        ...(idTrabajador !== null && { idTrabajador }),
        ...(desde && { desde }),
        ...(hasta && { hasta })
      }
    }));
  }
}
