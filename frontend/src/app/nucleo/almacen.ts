import { Service } from '@angular/core';

/** Almacenes de IndexedDB y la clave de cada uno. */
const CLAVES = { ajustes: 'id', borradores: 'usuarioId', cola: 'idOrigen' } as const;
export type NombreAlmacen = keyof typeof CLAVES;

export type Cambio = { en: NombreAlmacen; guardar: object } | { en: NombreAlmacen; borrar: string };

/**
 * Lo que la PWA guarda en el dispositivo (ADR-002): borradores, cola de pedidos y última configuración.
 *
 * Nunca el token (contrato §4.1) ni datos de contacto. Todas las operaciones fallan si el navegador no deja usar
 * IndexedDB: quien llama decide cómo seguir sin él.
 */
@Service()
export class Almacen {
  private conexion?: Promise<IDBDatabase>;

  async leer<T>(en: NombreAlmacen, clave: string): Promise<T | undefined> {
    const db = await this.abrir();
    return resultado<T | undefined>(db.transaction(en).objectStore(en).get(clave));
  }

  async leerTodos<T>(en: NombreAlmacen): Promise<T[]> {
    const db = await this.abrir();
    return resultado<T[]>(db.transaction(en).objectStore(en).getAll());
  }

  /** Aplica todos los cambios o ninguno. Al terminar ya están en el disco: sobreviven a un cierre inesperado. */
  async escribir(...cambios: Cambio[]): Promise<void> {
    const db = await this.abrir();
    const almacenes = [...new Set(cambios.map((cambio) => cambio.en))];
    const transaccion = db.transaction(almacenes, 'readwrite', { durability: 'strict' });
    for (const cambio of cambios) {
      const almacen = transaccion.objectStore(cambio.en);
      if ('guardar' in cambio) {
        almacen.put(cambio.guardar);
      } else {
        almacen.delete(cambio.borrar);
      }
    }
    return new Promise((resolver, rechazar) => {
      transaccion.oncomplete = () => resolver();
      transaccion.onabort = () => rechazar(transaccion.error);
    });
  }

  private abrir(): Promise<IDBDatabase> {
    this.conexion ??= new Promise((resolver, rechazar) => {
      const peticion = indexedDB.open('softworld', 1);
      peticion.onupgradeneeded = () => {
        for (const [nombre, keyPath] of Object.entries(CLAVES)) {
          peticion.result.createObjectStore(nombre, { keyPath });
        }
      };
      peticion.onsuccess = () => resolver(peticion.result);
      peticion.onerror = () => rechazar(peticion.error);
    });
    return this.conexion;
  }
}

function resultado<T>(peticion: IDBRequest): Promise<T> {
  return new Promise((resolver, rechazar) => {
    peticion.onsuccess = () => resolver(peticion.result as T);
    peticion.onerror = () => rechazar(peticion.error);
  });
}
