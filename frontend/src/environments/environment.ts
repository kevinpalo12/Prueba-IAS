/**
 * Configuración de producción (por defecto en `ng build`).
 * La API se sirve detrás del mismo dominio (proxy inverso), por eso la ruta es relativa:
 * evita CORS y no expone el host del backend.
 */
export const environment = {
  production: true,
  apiUrl: '/api',
};
