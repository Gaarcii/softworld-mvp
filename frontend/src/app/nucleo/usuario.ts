/** Roles del contrato (§4.2). */
export type Rol = 'COMERCIAL' | 'ALMACEN' | 'ADMINISTRACION' | 'SOPORTE' | 'OPERACION';

/** Bloque `usuario` del login (contrato §7.2). */
export interface Usuario {
  id: string;
  nombre: string;
  roles: Rol[];
}

export interface RespuestaLogin {
  token: string;
  caducaEn: string;
  usuario: Usuario;
}
