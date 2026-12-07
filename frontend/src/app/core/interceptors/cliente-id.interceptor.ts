import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { environment } from '../../../environments/environment';
import { SesionCliente } from '../session/sesion-cliente';

/** Agrega X-Cliente-Id solo a las llamadas a nuestra API. */
export const clienteIdInterceptor: HttpInterceptorFn = (req, next) => {
  const id = inject(SesionCliente).clienteId();
  return next(req.url.startsWith(environment.apiUrl + '/') ? req.clone({ setHeaders: { 'X-Cliente-Id': id } }) : req);
};
