import { DestroyRef, Injectable, inject, signal } from '@angular/core';

export const INACTIVIDAD_MS = 120_000; // SEG-14
export const AVISO_MS = 100_000; // WCAG 2.2.1: avisar 20 s antes y permitir extender

const EVENTOS = ['pointerdown', 'keydown', 'input', 'wheel', 'touchstart'] as const;

/**
 * Vigila la interacción del usuario. A los 100 s marca `aviso`; a los 120 s ejecuta `alExpirar`.
 * Cualquier interacción reinicia el conteo.
 */
@Injectable()
export class Inactividad {
  readonly aviso = signal(false);
  private alExpirar: () => void = () => {};
  private tAviso?: ReturnType<typeof setTimeout>;
  private tExpira?: ReturnType<typeof setTimeout>;
  private readonly reiniciarListener = () => this.reiniciar();

  constructor() {
    inject(DestroyRef).onDestroy(() => this.detener());
  }

  iniciar(alExpirar: () => void): void {
    this.alExpirar = alExpirar;
    EVENTOS.forEach((e) => document.addEventListener(e, this.reiniciarListener, { passive: true, capture: true }));
    this.reiniciar();
  }

  reiniciar(): void {
    clearTimeout(this.tAviso);
    clearTimeout(this.tExpira);
    this.aviso.set(false);
    this.tAviso = setTimeout(() => this.aviso.set(true), AVISO_MS);
    this.tExpira = setTimeout(() => {
      this.aviso.set(false);
      this.alExpirar();
      this.reiniciar();
    }, INACTIVIDAD_MS);
  }

  detener(): void {
    clearTimeout(this.tAviso);
    clearTimeout(this.tExpira);
    EVENTOS.forEach((e) => document.removeEventListener(e, this.reiniciarListener, { capture: true }));
  }
}
