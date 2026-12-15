import { Component, ElementRef, forwardRef, inject, input, OnChanges, signal, SimpleChanges, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import { catchError, EMPTY, Subject, switchMap, tap, timer } from 'rxjs';
import { Api, documentoTrabajador, mensajeError, SugerenciasTrabajadores, TrabajadorSugerido } from './api';

@Component({
  selector: 'app-buscador-trabajador',
  templateUrl: './buscador-trabajador.html',
  styleUrl: './buscador-trabajador.css',
  providers: [{
    provide: NG_VALUE_ACCESSOR,
    useExisting: forwardRef(() => BuscadorTrabajador),
    multi: true
  }]
})
export class BuscadorTrabajador implements ControlValueAccessor, OnChanges {
  private readonly api = inject(Api);
  private readonly campo = viewChild<ElementRef<HTMLElement>>('campo');
  private readonly lista = viewChild<ElementRef<HTMLUListElement>>('lista');
  private readonly consultas = new Subject<{ termino: string; pagina: number; idEmpresa: number | null; demora: number }>();
  private paginaSolicitada = 1;
  private alCambiar: (valor: TrabajadorSugerido | null) => void = () => {};
  private alTocar: () => void = () => {};

  readonly idCampo = input.required<string>();
  readonly idEmpresa = input<number | null>(null);
  readonly opcional = input(false);
  readonly seleccionado = signal<TrabajadorSugerido | null>(null);
  readonly deshabilitado = signal(false);
  readonly termino = signal('');
  readonly abierto = signal(false);
  readonly cargando = signal(false);
  readonly error = signal('');
  readonly resultados = signal<SugerenciasTrabajadores | null>(null);
  readonly activo = signal(-1);
  readonly documento = documentoTrabajador;

  constructor() {
    this.consultas.pipe(
      switchMap(({ termino, pagina, idEmpresa, demora }) => !termino ? EMPTY : timer(demora).pipe(
        switchMap(() => this.api.sugerirTrabajadores(termino, pagina, idEmpresa)),
        tap(resultados => {
          this.resultados.set(resultados);
          this.cargando.set(false);
        }),
        catchError(error => {
          this.error.set(mensajeError(error));
          this.cargando.set(false);
          return EMPTY;
        })
      )),
      takeUntilDestroyed()
    ).subscribe();
  }

  ngOnChanges(cambios: SimpleChanges) {
    if (cambios['idEmpresa'] && !cambios['idEmpresa'].firstChange) this.buscar(1);
  }

  writeValue(valor: TrabajadorSugerido | null) {
    this.seleccionado.set(valor ?? null);
    this.termino.set('');
    this.abierto.set(false);
    this.buscar(1);
  }

  registerOnChange(accion: (valor: TrabajadorSugerido | null) => void) { this.alCambiar = accion; }
  registerOnTouched(accion: () => void) { this.alTocar = accion; }
  setDisabledState(valor: boolean) {
    this.deshabilitado.set(valor);
    if (valor) this.abierto.set(false);
  }

  escribir(termino: string) {
    this.termino.set(termino);
    this.abierto.set(true);
    this.buscar(1, 300);
  }

  elegir(trabajador: TrabajadorSugerido) {
    const empresa = this.idEmpresa();
    if (this.deshabilitado() || (empresa !== null && trabajador.idEmpresa !== empresa)) return;
    this.writeValue(trabajador);
    this.alCambiar(trabajador);
    this.alTocar();
    requestAnimationFrame(() => this.campo()?.nativeElement.focus());
  }

  cambiar() {
    this.writeValue(null);
    this.alCambiar(null);
    requestAnimationFrame(() => this.campo()?.nativeElement.focus());
  }

  paginar(pagina: number) {
    this.campo()?.nativeElement.focus();
    this.buscar(pagina);
  }

  reintentar() {
    this.paginar(this.paginaSolicitada);
  }

  salir(evento: FocusEvent, contenedor: HTMLElement) {
    if (!contenedor.contains(evento.relatedTarget as Node | null)) {
      this.abierto.set(false);
      this.alTocar();
    }
  }

  navegar(evento: KeyboardEvent) {
    if (evento.key === 'Escape' && this.abierto()) {
      evento.preventDefault();
      this.abierto.set(false);
      return;
    }
    if (evento.key === 'Enter') {
      evento.preventDefault();
      const opcion = this.resultados()?.trabajadores[this.activo()];
      if (this.abierto() && opcion) this.elegir(opcion);
      return;
    }
    if (evento.key !== 'ArrowDown' && evento.key !== 'ArrowUp') return;
    const cantidad = this.resultados()?.trabajadores.length ?? 0;
    if (!cantidad) return;
    evento.preventDefault();
    this.abierto.set(true);
    const actual = this.activo();
    const indice = evento.key === 'ArrowDown'
      ? Math.min(actual + 1, cantidad - 1)
      : actual < 0 ? cantidad - 1 : Math.max(0, actual - 1);
    this.activo.set(indice);
    requestAnimationFrame(() => this.lista()?.nativeElement.children.item(indice)?.scrollIntoView({ block: 'nearest' }));
  }

  private buscar(pagina: number, demora = 0) {
    const termino = this.termino().trim();
    this.paginaSolicitada = pagina;
    this.resultados.set(null);
    this.activo.set(-1);
    this.error.set('');
    this.cargando.set(Boolean(termino));
    this.consultas.next({ termino, pagina, idEmpresa: this.idEmpresa(), demora });
  }
}
