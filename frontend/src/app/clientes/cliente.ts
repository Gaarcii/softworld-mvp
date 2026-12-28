export type EstadoCliente = 'ACTIVO' | 'INACTIVO';

/** Cada resultado de la búsqueda (contrato §7.3). Sin datos de contacto: solo van en la ficha. */
export interface ResumenCliente {
  id: string;
  nombre: string;
  estado: EstadoCliente;
}

export interface FichaCliente extends ResumenCliente {
  contacto: { telefono: string | null; email: string | null };
}
