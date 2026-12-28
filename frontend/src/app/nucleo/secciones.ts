import { Rol } from './usuario';

export interface Seccion {
  ruta: string;
  titulo: string;
  roles: readonly Rol[];
}

/**
 * Pantallas de la aplicación y quién las ve, según la matriz de permisos del contrato (§4.3).
 *
 * De aquí salen el menú y los permisos de las rutas. La primera sección visible es la página de inicio de cada rol.
 * Ocultar una pantalla es comodidad, no seguridad: el permiso lo comprueba siempre el servidor.
 */
export const SECCIONES = {
  bandeja: { ruta: 'bandeja', titulo: 'Bandeja de reservas', roles: ['ALMACEN'] },
  clientes: {
    ruta: 'clientes',
    titulo: 'Clientes',
    roles: ['COMERCIAL', 'ADMINISTRACION', 'SOPORTE'],
  },
  nuevoPedido: { ruta: 'nuevo-pedido', titulo: 'Nuevo pedido', roles: ['COMERCIAL'] },
  pedidos: {
    ruta: 'pedidos',
    titulo: 'Pedidos',
    roles: ['COMERCIAL', 'ALMACEN', 'ADMINISTRACION', 'SOPORTE'],
  },
  metricas: { ruta: 'metricas', titulo: 'Métricas', roles: ['OPERACION'] },
} as const satisfies Record<string, Seccion>;

export const LISTA_SECCIONES: readonly Seccion[] = Object.values(SECCIONES);
