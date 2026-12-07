import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  ElementRef,
  Injector,
  OnInit,
  afterNextRender,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { startWith } from 'rxjs';
import { formatoPesos, enmascarar } from '../../shared/utils/formato';
import { Inactividad } from '../../core/inactivity/inactividad';
import { CLIENTES_DEMO, SesionCliente } from '../../core/session/sesion-cliente';
import {
  CuentaPropia,
  Movimiento,
  SolicitudTransferencia,
  TransferenciaExitosa,
  TransferenciaRechazada,
} from '../../domain/models/transferencia';
import { MENSAJES_RECHAZO, REGLAS, calcularGmf, cuentasDistintas, validadores } from '../../domain/rules/validacion';
import { TransferenciasApi } from '../../services/transferencias-api';

type Paso = 'editando' | 'confirmando' | 'enviando';
type Resultado =
  | { tipo: 'exito'; datos: TransferenciaExitosa }
  | { tipo: 'rechazo'; mensaje: string }
  | { tipo: 'incierto' } // red caída / timeout / 5xx: NO sabemos si se debitó
  | { tipo: 'error'; mensaje: string };

function nuevaClave(): string {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

@Component({
  selector: 'app-transferir',
  imports: [ReactiveFormsModule, DatePipe],
  providers: [Inactividad],
  templateUrl: './transferir.html',
  styleUrl: './transferir.scss',
})
export class Transferir implements OnInit {
  private readonly api = inject(TransferenciasApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly injector = inject(Injector);
  protected readonly sesion = inject(SesionCliente);
  protected readonly inactividad = inject(Inactividad);

  protected readonly reglas = REGLAS;
  protected readonly clientes = CLIENTES_DEMO;
  protected readonly pesos = (v: number) => formatoPesos.format(v);
  protected readonly enmascarar = enmascarar;

  protected readonly form = this.fb.group(
    {
      origen: ['', validadores.cuenta],
      destino: ['', validadores.cuenta],
      monto: ['', validadores.monto],
      descripcion: ['', validadores.descripcion],
    },
    { validators: cuentasDistintas },
  );

  protected readonly cuentas = signal<CuentaPropia[]>([]);
  protected readonly movimientos = signal<Movimiento[]>([]);
  protected readonly cargandoListado = signal(false);
  protected readonly errorListado = signal<string | null>(null);
  protected readonly paso = signal<Paso>('editando');
  protected readonly resultado = signal<Resultado | null>(null);
  protected readonly anuncio = signal('');

  /** Operación cuyo resultado se desconoce: si se reintenta con los mismos datos se reutiliza la clave. */
  private pendiente: { clave: string; firma: string } | null = null;
  private clave = nuevaClave();

  private readonly valores = toSignal(this.form.valueChanges.pipe(startWith(this.form.getRawValue())), {
    initialValue: this.form.getRawValue(),
  });

  protected readonly cuentaOrigen = computed(() => this.cuentas().find((c) => c.numero === this.valores().origen));
  protected readonly montoValido = computed(() => {
    const m = Number(this.valores().monto);
    return /^\d+$/.test(String(this.valores().monto)) && m >= REGLAS.montoMinimo && m <= REGLAS.montoMaximo;
  });
  protected readonly gmf = computed(() =>
    this.montoValido() ? calcularGmf(Number(this.valores().monto), this.cuentaOrigen()?.exentaGmf ?? false) : 0,
  );
  protected readonly total = computed(() => (this.montoValido() ? Number(this.valores().monto) + this.gmf() : 0));

  private readonly resultadoRef = viewChild<ElementRef<HTMLElement>>('resultadoRef');
  private readonly confirmarRef = viewChild<ElementRef<HTMLElement>>('confirmarRef');

  ngOnInit(): void {
    this.iniciarSesion(this.sesion.clienteId());
    this.form.controls.origen.valueChanges.subscribe((n) => n && this.cargarListado(n));
    this.inactividad.iniciar(() => this.expirar());
  }

  protected cambiarCliente(id: string): void {
    this.limpiar();
    this.iniciarSesion(id);
  }

  private iniciarSesion(id: string): void {
    this.sesion.autenticar(id).subscribe({
      next: () => this.cargarCuentas(),
      error: () => this.errorListado.set('No pudimos iniciar tu sesión. Recarga la página.'),
    });
  }

  private cargarCuentas(): void {
    this.api.cuentas().subscribe({
      next: (cs) => {
        this.cuentas.set(cs);
        const actual = cs.find((c) => c.numero === this.form.controls.origen.value);
        const preferida = actual ?? cs.find((c) => c.estado === 'ACTIVA') ?? cs[0];
        if (preferida && !actual) this.form.controls.origen.setValue(preferida.numero);
        if (!preferida) this.movimientos.set([]);
      },
      error: () => this.errorListado.set('No pudimos cargar tus cuentas. Recarga la página.'),
    });
  }

  protected cargarListado(numero = this.form.controls.origen.value): void {
    if (!numero) return;
    this.cargandoListado.set(true);
    this.api.movimientos(numero).subscribe({
      next: (p) => {
        this.movimientos.set(p.items);
        this.errorListado.set(null);
        this.cargandoListado.set(false);
      },
      error: () => {
        // Lección del incidente: un fallo del listado NUNCA se presenta como fallo de la transferencia.
        this.errorListado.set('No pudimos actualizar el listado de transferencias. Esto no afecta tus operaciones.');
        this.cargandoListado.set(false);
      },
    });
  }

  protected revisar(): void {
    this.resultado.set(null);
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.enfocar('[aria-invalid="true"]');
      return;
    }
    this.paso.set('confirmando');
    afterNextRender(() => this.confirmarRef()?.nativeElement.focus(), { injector: this.injector });
  }

  protected volver(): void {
    this.paso.set('editando');
    this.enfocar('#monto');
  }

  protected confirmar(): void {
    if (this.paso() === 'enviando') return; // evita doble envío
    const v = this.form.getRawValue();
    const solicitud: SolicitudTransferencia = {
      cuentaOrigen: v.origen,
      cuentaDestino: v.destino,
      monto: Number(v.monto),
      ...(v.descripcion.trim() ? { descripcion: v.descripcion.trim() } : {}),
    };
    const firma = JSON.stringify(solicitud);
    // Reintento de la MISMA operación de resultado incierto: misma clave → el servidor no duplica.
    this.clave = this.pendiente?.firma === firma ? this.pendiente.clave : nuevaClave();
    this.pendiente = { clave: this.clave, firma };
    this.paso.set('enviando');

    this.api.transferir(solicitud, this.clave).subscribe({
      next: (datos) => {
        this.pendiente = null;
        this.mostrar({ tipo: 'exito', datos });
        this.form.patchValue({ destino: '', monto: '', descripcion: '' });
        this.form.markAsUntouched();
        this.cargarCuentas();
        this.cargarListado();
      },
      error: (e: HttpErrorResponse) => this.manejarError(e),
    });
  }

  private manejarError(e: HttpErrorResponse): void {
    if (e.status === 422) {
      this.pendiente = null;
      const r = e.error as TransferenciaRechazada;
      this.mostrar({ tipo: 'rechazo', mensaje: MENSAJES_RECHAZO[r?.motivo] ?? 'La transferencia fue rechazada.' });
      this.cargarListado(); // el intento rechazado también queda registrado
      return;
    }
    if (e.status === 0 || e.status >= 500 || e.status === 409) {
      this.mostrar({ tipo: 'incierto' }); // se conserva `pendiente` para reintentar sin duplicar
      return;
    }
    this.pendiente = null;
    const mensajes: Record<number, string> = {
      400: 'Algún dato no tiene el formato correcto. Revisa el formulario.',
      401: 'Tu sesión no es válida. Ingresa de nuevo.',
      403: 'No tienes permiso para operar con esa cuenta.',
    };
    this.mostrar({ tipo: 'error', mensaje: mensajes[e.status] ?? 'Ocurrió un error inesperado.' });
  }

  private mostrar(r: Resultado): void {
    this.resultado.set(r);
    this.paso.set('editando');
    afterNextRender(() => this.resultadoRef()?.nativeElement.focus(), { injector: this.injector });
  }

  private limpiar(): void {
    this.form.reset();
    this.pendiente = null;
    this.clave = nuevaClave();
    this.paso.set('editando');
    this.resultado.set(null);
  }

  /** SEG-14: tras 120 s sin interacción se borran los datos ingresados. */
  protected expirar(): void {
    const origen = this.form.controls.origen.value;
    this.limpiar();
    this.form.controls.origen.setValue(origen, { emitEvent: false });
    this.anuncio.set('Por tu seguridad borramos los datos del formulario tras 2 minutos de inactividad.');
  }

  protected invalido(campo: 'origen' | 'destino' | 'monto' | 'descripcion'): boolean {
    const c = this.form.controls[campo];
    const misma = campo === 'destino' && this.form.hasError('mismaCuenta');
    return (c.invalid || misma) && (c.touched || c.dirty);
  }

  private enfocar(selector: string): void {
    afterNextRender(
      () => (document.querySelector('app-transferir ' + selector) as HTMLElement | null)?.focus(),
      { injector: this.injector },
    );
  }
}
