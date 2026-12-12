import { jsPDF } from 'jspdf';
import { Salto } from './api';

/** Genera el informe a partir de una evaluación ya guardada. */
export function generarReporteSalto(fila: Salto, documento: string): Blob {
  const pdf = new jsPDF({ unit: 'mm', format: 'a4' });
  const ancho = pdf.internal.pageSize.getWidth();
  const fecha = new Intl.DateTimeFormat('es-PE', {
    timeZone: 'America/Lima', dateStyle: 'short', timeStyle: 'short'
  }).format(new Date(fila.fechaEvaluacion));
  const numero = (valor: number) => new Intl.NumberFormat('es-PE', { maximumFractionDigits: 2 }).format(valor);
  const linea = (titulo: string, valor: string, y: number) => {
    pdf.setFont('helvetica', 'normal'); pdf.setFontSize(10); pdf.setTextColor(91, 112, 107);
    pdf.text(titulo, 20, y);
    pdf.setFont('helvetica', 'bold'); pdf.setFontSize(11); pdf.setTextColor(24, 56, 50);
    pdf.text(pdf.splitTextToSize(valor, ancho - 40), 20, y + 7);
  };

  pdf.setFillColor(20, 105, 83); pdf.rect(0, 0, ancho, 34, 'F');
  pdf.setTextColor(255, 255, 255); pdf.setFont('helvetica', 'bold'); pdf.setFontSize(20);
  pdf.text('NutriSalud', 20, 15);
  pdf.setFont('helvetica', 'normal'); pdf.setFontSize(10); pdf.text('Salud ocupacional', 20, 23);
  pdf.setTextColor(24, 56, 50); pdf.setFont('helvetica', 'bold'); pdf.setFontSize(18);
  pdf.text('Resultado de salto vertical', 20, 49);
  pdf.setFont('helvetica', 'normal'); pdf.setFontSize(10); pdf.setTextColor(91, 112, 107);
  pdf.text(`Prueba N.º ${fila.idSalto}  |  ${fecha} (hora de Lima)`, 20, 57);
  linea('TRABAJADOR', `${fila.trabajador.nombres} ${fila.trabajador.apellidos}`, 70);
  linea('DOCUMENTO', documento, 88);
  linea('MASA CORPORAL', `${numero(fila.masaKg)} kg`, 106);
  linea('ALCANCE DE PIE', `${numero(fila.alcancePieCm)} cm`, 124);
  linea('ALCANCE EN SALTO', `${numero(fila.alcanceSaltoCm)} cm`, 142);
  pdf.setFillColor(235, 246, 241); pdf.roundedRect(20, 157, ancho - 40, 38, 3, 3, 'F');
  pdf.setTextColor(20, 105, 83); pdf.setFont('helvetica', 'bold'); pdf.setFontSize(13);
  pdf.text(`Altura del salto: ${numero(fila.alturaSaltoCm)} cm`, 26, 169);
  pdf.text(`Potencia pico estimada: ${numero(fila.indicadorRendimiento)} W`, 26, 179);
  pdf.setFont('helvetica', 'normal'); pdf.setFontSize(10);
  pdf.text(`Potencia relativa estimada: ${numero(fila.indicadorRendimiento / fila.masaKg)} W/kg`, 26, 188);
  pdf.setTextColor(91, 112, 107); pdf.setFontSize(10); pdf.text('OBSERVACIONES', 20, 211);
  pdf.setTextColor(24, 56, 50);
  const observaciones: string[] = pdf.splitTextToSize(fila.observaciones || 'Sin observaciones.', ancho - 40);
  let y = 219;
  for (const texto of observaciones) {
    if (y > 275) { pdf.addPage(); y = 20; }
    pdf.text(texto, 20, y); y += 5;
  }
  return pdf.output('blob');
}
