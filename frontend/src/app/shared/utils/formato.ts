/** Utilidades de presentación reutilizables entre features. */

export const formatoPesos = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0,
});

/** Deja visibles solo los últimos 4 dígitos: 0012004410 → XXXXXX4410. */
export function enmascarar(numero: string): string {
  return numero.length <= 4 ? numero : 'X'.repeat(numero.length - 4) + numero.slice(-4);
}
