import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import axe from 'axe-core';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { clienteIdInterceptor } from '../../core/interceptors/cliente-id.interceptor';
import { AVISO_MS, INACTIVIDAD_MS } from '../../core/inactivity/inactividad';
import { calcularGmf } from '../../domain/rules/validacion';
import { Transferir } from './transferir';

const CUENTAS = [{ numero: '0012000033', tipo: 'AHORROS', estado: 'ACTIVA', saldo: 1_004_000, exentaGmf: false }];
const LISTADO_URL = '/api/cuentas/0012000033/transferencias?limite=10';

describe('validacion (contrato espejo del servidor)', () => {
  it('calcula el GMF 4x1000 redondeando hacia arriba y respeta la exención', () => {
    expect(calcularGmf(200_000, false)).toBe(800);
    expect(calcularGmf(1_000_001, false)).toBe(4_001);
    expect(calcularGmf(12_500_000, false)).toBe(50_000);
    expect(calcularGmf(2_000_000, true)).toBe(0);
  });
});

describe('Transferir', () => {
  let fixture: ComponentFixture<Transferir>;
  let http: HttpTestingController;
  let el: HTMLElement;

  async function crear(): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [Transferir],
      providers: [provideHttpClient(withInterceptors([clienteIdInterceptor])), provideHttpClientTesting()],
    }).compileComponents();
    fixture = TestBed.createComponent(Transferir);
    http = TestBed.inject(HttpTestingController);
    el = fixture.nativeElement;
    fixture.detectChanges();
    const login = http.expectOne('/api/auth/token');
    expect(login.request.body).toEqual({ clienteId: 'C-233' });
    login.flush({ accessToken: 'jwt-prueba', tokenType: 'Bearer', expiresIn: 900 });
    http.expectOne('/api/cuentas').flush(CUENTAS);
    http.expectOne(LISTADO_URL).flush({ items: [], siguienteCursor: null });
    await estable();
  }

  async function estable(): Promise<void> {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function escribir(id: string, valor: string): void {
    const input = el.querySelector<HTMLInputElement>('#' + id)!;
    input.value = valor;
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new Event('blur'));
  }

  function boton(texto: string): HTMLButtonElement {
    const b = [...el.querySelectorAll('button')].find((x) => x.textContent?.includes(texto));
    if (!b) throw new Error('No se encontró el botón ' + texto);
    return b as HTMLButtonElement;
  }

  async function llenarYConfirmar(destino = '0012004410', monto = '200000'): Promise<void> {
    escribir('destino', destino);
    escribir('monto', monto);
    await estable();
    boton('Continuar').click();
    await estable();
    boton('Confirmar transferencia').click();
    await estable();
  }

  afterEach(() => {
    http?.verify();
    vi.useRealTimers();
    TestBed.resetTestingModule();
  });

  describe('flujos', () => {
    beforeEach(crear);

    it('muestra la vista previa del GMF y el total mientras se escribe', async () => {
      escribir('monto', '200000');
      await estable();
      expect(el.querySelector('.gmf')?.textContent).toContain('800');
      expect(el.querySelector('.gmf')?.textContent).toMatch(/200\.800/);
    });

    it('éxito: envía cabeceras de cliente e idempotencia, informa y recarga el listado', async () => {
      await llenarYConfirmar();
      const post = http.expectOne('/api/transferencias');
      expect(post.request.headers.get('X-Cliente-Id')).toBe('C-233');
      expect(post.request.headers.get('Authorization')).toBe('Bearer jwt-prueba');
      expect(post.request.headers.get('Idempotency-Key')).toBeTruthy();
      expect(post.request.body).toEqual({ cuentaOrigen: '0012000033', cuentaDestino: '0012004410', monto: 200_000 });
      post.flush({ id: 't1', estado: 'EXITOSA', monto: 200_000, gmf: 800, saldoOrigen: 803_200, fecha: '2026-12-07T20:00:00Z' },
        { status: 201, statusText: 'Created' });
      http.expectOne('/api/cuentas').flush(CUENTAS);
      http.expectOne(LISTADO_URL).flush({ items: [], siguienteCursor: null });
      await estable();
      expect(el.querySelector('.resultado.ok')?.textContent).toContain('Transferencia exitosa');
      expect(el.querySelector<HTMLInputElement>('#destino')!.value).toBe('');
    });

    it('rechazo 422: muestra el motivo en lenguaje claro', async () => {
      await llenarYConfirmar('0012004410', '1000001');
      http.expectOne('/api/transferencias').flush({ id: 't2', estado: 'RECHAZADA', motivo: 'SALDO_INSUFICIENTE' },
        { status: 422, statusText: 'Unprocessable' });
      http.expectOne(LISTADO_URL).flush({ items: [], siguienteCursor: null });
      await estable();
      const alerta = el.querySelector('[role="alert"].resultado');
      expect(alerta?.textContent).toContain('Saldo insuficiente');
    });

    it('error de red: resultado incierto y el reintento reutiliza la misma clave (no duplica)', async () => {
      await llenarYConfirmar();
      const primero = http.expectOne('/api/transferencias');
      const clave = primero.request.headers.get('Idempotency-Key');
      primero.error(new ProgressEvent('error'), { status: 0, statusText: 'Unknown' });
      await estable();
      expect(el.querySelector('[role="alert"]')?.textContent).toContain('No pudimos confirmar el resultado');

      boton('Reintentar').click();
      await estable();
      const segundo = http.expectOne('/api/transferencias');
      expect(segundo.request.headers.get('Idempotency-Key')).toBe(clave);
      segundo.flush({ id: 't1', estado: 'EXITOSA', monto: 200_000, gmf: 800, saldoOrigen: 803_200, fecha: '2026-12-07T20:00:00Z' },
        { status: 201, statusText: 'Created' });
      http.expectOne('/api/cuentas').flush(CUENTAS);
      http.expectOne(LISTADO_URL).flush({ items: [], siguienteCursor: null });
      await estable();
      expect(el.querySelector('.resultado.ok')).toBeTruthy();
    });

    it('regresión del incidente: si el POST es 201 y el listado da 504, se informa éxito, no fallo', async () => {
      await llenarYConfirmar();
      http.expectOne('/api/transferencias').flush(
        { id: 't1', estado: 'EXITOSA', monto: 200_000, gmf: 800, saldoOrigen: 803_200, fecha: '2026-12-07T20:00:00Z' },
        { status: 201, statusText: 'Created' });
      http.expectOne('/api/cuentas').flush(CUENTAS);
      http.expectOne(LISTADO_URL).flush(null, { status: 504, statusText: 'Gateway Timeout' });
      await estable();
      expect(el.querySelector('.resultado.ok')?.textContent).toContain('Transferencia exitosa');
      expect(el.textContent).not.toContain('No se realizó la transferencia');
      expect(el.querySelector('.aviso-listado')?.textContent).toContain('No pudimos actualizar el listado');
    });

    it('valida igual que el servidor y no envía datos inválidos', async () => {
      escribir('destino', '001200003'); // 9 dígitos
      escribir('monto', '999');
      await estable();
      boton('Continuar').click();
      await estable();
      expect(el.querySelector('#destino')?.getAttribute('aria-invalid')).toBe('true');
      expect(el.querySelector('#monto-error')?.textContent).toContain('mínimo');
      escribir('destino', '0012000033'); // misma cuenta
      escribir('monto', '5000001');
      await estable();
      expect(el.querySelector('#destino-error')?.textContent).toContain('distinta');
      expect(el.querySelector('#monto-error')?.textContent).toContain('máximo');
      http.expectNone('/api/transferencias');
    });

    it('accesibilidad: sin violaciones de axe (WCAG 2.x A/AA)', async () => {
      escribir('monto', '999');
      await estable();
      const r = await axe.run(el, { runOnly: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'],
        rules: { 'color-contrast': { enabled: false } } }); // jsdom no calcula estilos; contraste revisado a mano
      expect(r.violations.map((v) => `${v.id}: ${v.help}`)).toEqual([]);
    });
  });

  it('SEG-14: avisa a los 100 s y borra el formulario a los 120 s de inactividad', async () => {
    vi.useFakeTimers();
    await crear();
    escribir('destino', '0012004410');
    escribir('monto', '200000');
    await estable();
    vi.advanceTimersByTime(AVISO_MS);
    await estable();
    expect(el.querySelector('.aviso')?.textContent).toContain('20 segundos');
    vi.advanceTimersByTime(INACTIVIDAD_MS - AVISO_MS);
    await estable();
    expect(el.querySelector<HTMLInputElement>('#destino')!.value).toBe('');
    expect(el.querySelector<HTMLInputElement>('#monto')!.value).toBe('');
    expect(el.querySelector('[role="status"]')?.textContent).toContain('inactividad');
  });
});
