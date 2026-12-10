import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Api, clasificaciones, Imc, mensajeError, Salto, Trabajador } from './api';

@Component({
  selector: 'app-evaluaciones',
  imports: [FormsModule, DatePipe, DecimalPipe, RouterLink],
  templateUrl: './evaluaciones.html'
})
export class Evaluaciones implements OnInit {
  private readonly api = inject(Api);
  readonly esImc = inject(ActivatedRoute).snapshot.data['tipo'] === 'imc';
  readonly clasificaciones = clasificaciones;
  readonly trabajadores = signal<Trabajador[]>([]);
  readonly imc = signal<Imc | null>(null);
  readonly salto = signal<Salto | null>(null);
  readonly vistaPrevia = signal<{ valor: number; detalle: string } | null>(null);
  readonly ocupado = signal(false);
  readonly error = signal('');
  readonly confirmacion = signal('');
  idTrabajador: number | null = null;
  idConsulta: number | null = null;
  masa: number | null = null;
  talla: number | null = null;
  alcancePie: number | null = null;
  alcanceSalto: number | null = null;
  observaciones = '';

  ngOnInit() {
    void this.operar(async () => this.trabajadores.set(await this.api.listarTrabajadores()));
  }

  invalidar() {
    this.vistaPrevia.set(null);
    this.confirmacion.set('');
  }

  calcular(form: NgForm) {
    if (form.invalid) return;
    this.error.set('');
    this.imc.set(null);
    this.salto.set(null);
    this.confirmacion.set('');
    this.vistaPrevia.set(null);
    const masa = this.medidaEnCentésimas(this.masa);
    const talla = this.medidaEnCentésimas(this.talla);
    const pie = this.medidaEnCentésimas(this.alcancePie);
    const alcance = this.medidaEnCentésimas(this.alcanceSalto);
    if (masa === null || (this.esImc ? talla === null : pie === null || alcance === null)) {
      this.error.set('Ingresa las medidas con un máximo de dos decimales.');
      return;
    }
    if (this.esImc && talla !== null) {
      const valor = Math.round(masa * 10000 / (talla * talla)) / 100;
      const categoria = valor < 18.5 ? 'BAJO_PESO' : valor < 25 ? 'NORMAL' : valor < 30 ? 'SOBREPESO' : 'OBESIDAD';
      this.vistaPrevia.set({ valor, detalle: 'Clasificación: ' + clasificaciones[categoria] });
    } else if (pie !== null && alcance !== null) {
      const diferencia = alcance - pie;
      const potencia = Math.round((607 * diferencia + 453 * masa - 2_055_000) / 10) / 100;
      if (diferencia <= 0 || diferencia > 15000 || potencia <= 0) {
        this.error.set('El salto debe superar el alcance de pie por un máximo de 150 cm y producir un indicador positivo.');
        return;
      }
      this.vistaPrevia.set({ valor: diferencia / 100, detalle: 'Potencia pico estimada: ' + potencia + ' W' });
    }
  }

  guardar(form: NgForm) {
    if (form.invalid || !this.vistaPrevia() || this.idTrabajador === null || this.masa === null) return;
    const idTrabajador = this.idTrabajador;
    const masa = this.masa;
    const talla = this.talla;
    const pie = this.alcancePie;
    const alcance = this.alcanceSalto;
    const observaciones = this.observaciones.trim() || null;
    return this.operar(async () => {
      if (this.esImc && talla !== null) {
        const evaluacion = await this.api.registrarImc({ idTrabajador, pesoKg: masa, tallaM: talla, observaciones });
        this.imc.set(evaluacion);
        this.idConsulta = evaluacion.idImc;
      } else if (pie !== null && alcance !== null) {
        const evaluacion = await this.api.registrarSalto({
          idTrabajador, masaKg: masa, alcancePieCm: pie, alcanceSaltoCm: alcance, observaciones
        });
        this.salto.set(evaluacion);
        this.idConsulta = evaluacion.idSalto;
      }
      this.vistaPrevia.set(null);
      this.confirmacion.set('Evaluación guardada.');
    });
  }

  consultar() {
    const id = this.idConsulta;
    if (id === null || !Number.isSafeInteger(id) || id <= 0) return;
    return this.operar(async () => {
      this.imc.set(null);
      this.salto.set(null);
      this.vistaPrevia.set(null);
      this.confirmacion.set('');
      if (this.esImc) this.imc.set(await this.api.consultarImc(id));
      else this.salto.set(await this.api.consultarSalto(id));
    });
  }

  private medidaEnCentésimas(valor: number | null): number | null {
    if (valor === null || !Number.isFinite(valor)) return null;
    const escalado = valor * 100;
    const entero = Math.round(escalado);
    return Math.abs(escalado - entero) < 0.000001 ? entero : null;
  }

  private async operar(accion: () => Promise<void>) {
    if (this.ocupado()) return;
    this.ocupado.set(true);
    this.error.set('');
    try {
      await accion();
    } catch (error) {
      this.error.set(mensajeError(error));
    } finally {
      this.ocupado.set(false);
    }
  }
}
