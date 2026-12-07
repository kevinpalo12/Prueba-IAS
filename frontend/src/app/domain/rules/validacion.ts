import { AbstractControl, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';

/**
 * Contrato espejo de las reglas del servidor (TransferenciaRequest.java y ReglasTransferencia.java).
 * Si cambia una regla en el backend, se cambia aquí; las pruebas de ambos lados usan los mismos límites.
 * El cliente valida para guiar al usuario; la autoridad sigue siendo el servidor.
 */
export const REGLAS = {
  cuentaPatron: /^\d{10}$/,
  montoMinimo: 1_000,
  montoMaximo: 5_000_000,
  descripcionMaximo: 60,
  // Sin caracteres de control ni de formato invisibles (igual que [^\p{Cc}\p{Cf}]* en el servidor).
  descripcionPatron: /^[^\p{Cc}\p{Cf}]*$/u,
} as const;

/** GMF 4x1000 redondeado hacia arriba al peso; 0 si la cuenta origen está exenta. */
export function calcularGmf(monto: number, exenta: boolean): number {
  if (exenta || !Number.isInteger(monto) || monto <= 0) return 0;
  return Math.floor((monto * 4 + 999) / 1000);
}

const entero: ValidatorFn = (c: AbstractControl): ValidationErrors | null =>
  c.value === null || c.value === '' || Number.isInteger(Number(c.value)) ? null : { entero: true };

export const validadores = {
  cuenta: [Validators.required, Validators.pattern(REGLAS.cuentaPatron)],
  monto: [Validators.required, entero, Validators.min(REGLAS.montoMinimo), Validators.max(REGLAS.montoMaximo)],
  descripcion: [Validators.maxLength(REGLAS.descripcionMaximo), Validators.pattern(REGLAS.descripcionPatron)],
};

/** Validador de grupo: origen y destino no pueden ser la misma cuenta (MISMA_CUENTA). */
export const cuentasDistintas: ValidatorFn = (g: AbstractControl): ValidationErrors | null => {
  const origen = g.get('origen')?.value;
  const destino = g.get('destino')?.value;
  return origen && destino && origen === destino ? { mismaCuenta: true } : null;
};

/** Mensajes en lenguaje claro para cada motivo de rechazo del servidor (422). */
export const MENSAJES_RECHAZO: Record<string, string> = {
  SALDO_INSUFICIENTE: 'Saldo insuficiente para cubrir el monto más el GMF.',
  LIMITE_DIARIO: 'Superas el límite diario de $5.000.000 en transferencias.',
  CUENTA_NO_OPERA: 'Una de las cuentas no puede operar en este momento.',
  MISMA_CUENTA: 'La cuenta de destino debe ser distinta a la de origen.',
  CUENTA_INEXISTENTE: 'La cuenta de destino no existe.',
};
