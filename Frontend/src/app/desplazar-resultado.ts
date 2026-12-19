/** Lleva el foco y la vista al panel sin animación cuando el usuario reduce el movimiento. */
export function desplazarResultado(panel: HTMLElement) {
  panel.focus({ preventScroll: true });
  const movimientoReducido = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  panel.scrollIntoView({ behavior: movimientoReducido ? 'instant' : 'smooth', block: 'start' });
}
