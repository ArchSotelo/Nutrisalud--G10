import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';

export interface PuntoEvolucion {
  id: number;
  fecha: string;
  valor: number;
}

@Component({
  selector: 'app-grafico-evolucion',
  imports: [DatePipe, DecimalPipe],
  templateUrl: './grafico-evolucion.html',
  styleUrl: './grafico-evolucion.css'
})
export class GraficoEvolucion {
  readonly titulo = input.required<string>();
  readonly unidad = input.required<string>();
  readonly evaluaciones = input.required<readonly PuntoEvolucion[]>();
  readonly referenciaImc = input(false);

  readonly puntos = computed(() => [...this.evaluaciones()].reverse());
  readonly escala = computed(() => {
    const valores = this.puntos().map(punto => punto.valor);
    if (this.referenciaImc()) valores.push(18.5, 25);
    return {
      minimo: valores.length ? Math.max(0, Math.floor((Math.min(...valores) - 2) / 5) * 5) : 0,
      maximo: Math.ceil((Math.max(...valores, 0) + 2) / 5) * 5
    };
  });
  readonly puntosGraficados = computed(() => {
    const puntos = this.puntos();
    if (!puntos.length) return [];
    const inicio = Date.parse(puntos[0].fecha);
    const duracion = Date.parse(puntos[puntos.length - 1].fecha) - inicio;
    return puntos.map((punto, indice) => ({
      ...punto,
      x: puntos.length === 1 ? 230 : 50 + 360 * (duracion > 0
        ? (Date.parse(punto.fecha) - inicio) / duracion
        : indice / (puntos.length - 1)),
      y: this.posicionY(punto.valor)
    }));
  });
  readonly linea = computed(() => this.puntosGraficados().map(punto => `${punto.x},${punto.y}`).join(' '));

  posicionY(valor: number) {
    const { minimo, maximo } = this.escala();
    return 155 - (valor - minimo) * 130 / (maximo - minimo);
  }
}
