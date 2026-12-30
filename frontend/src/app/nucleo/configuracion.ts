import { inject, Service, signal } from '@angular/core';
import { Almacen } from './almacen';

const ESPERA_MAXIMA_MS = 3_000;

interface Ajustes {
  colaSinConexion: boolean;
}

/**
 * Lee `config.json`, que se puede cambiar en el servidor sin generar otra versión de la PWA (R4-11, contrato §6.3).
 *
 * Si no se puede leer (por ejemplo, sin red), vale la última configuración leída en este dispositivo.
 */
@Service()
export class Configuracion {
  private readonly almacen = inject(Almacen);
  private readonly ajustes = signal<Ajustes>({ colaSinConexion: false });

  /** Interruptor de la cola de pedidos sin conexión (HU-06). */
  colaSinConexion(): boolean {
    return this.ajustes().colaSinConexion;
  }

  async cargar(): Promise<void> {
    try {
      const ajustes = await descargar();
      this.ajustes.set(ajustes);
      await this.almacen.escribir({ en: 'ajustes', guardar: { id: 'config', ...ajustes } });
    } catch {
      const guardados = await this.almacen
        .leer<Ajustes>('ajustes', 'config')
        .catch(() => undefined);
      if (guardados) {
        this.ajustes.set({ colaSinConexion: guardados.colaSinConexion });
      }
    }
  }
}

async function descargar(): Promise<Ajustes> {
  const respuesta = await fetch('/config.json', {
    cache: 'no-store',
    headers: { 'ngsw-bypass': 'true' },
    signal: AbortSignal.timeout(ESPERA_MAXIMA_MS),
  });
  if (!respuesta.ok) {
    throw new Error(`config.json: ${respuesta.status}`);
  }
  const contenido = (await respuesta.json()) as Partial<Ajustes>;
  return { colaSinConexion: contenido.colaSinConexion === true };
}
