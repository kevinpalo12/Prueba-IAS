import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { environment } from '../../../environments/environment';
import { SesionCliente } from '../session/sesion-cliente';

/**
 * Agrega a las llamadas de nuestra API el token (Authorization: Bearer) y el cliente (X-Cliente-Id).
 * El servidor valida el token y que su `sub` coincida con X-Cliente-Id.
 */
export const clienteIdInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith(environment.apiUrl + '/') || req.url.endsWith('/auth/token')) return next(req);
  const sesion = inject(SesionCliente);
  const token = sesion.token();
  return next(
    req.clone({
      setHeaders: {
        'X-Cliente-Id': sesion.clienteId(),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
    }),
  );
};
