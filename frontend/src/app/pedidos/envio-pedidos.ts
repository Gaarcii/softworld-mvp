import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Service } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ResumenCliente } from '../clientes/cliente';
import { API } from '../nucleo/api';
import { aProblema, Problema } from '../nucleo/problema';
import { Pedido, PeticionPedido } from './pedido';
import { Producto } from './producto';

/** Respuestas con las que el servidor descarta el pedido. Con cualquier otro fallo no se sabe si llegó (§6.3 y §9.3). */
const RECHAZO_DEFINITIVO = [400, 403, 404, 409, 422];

export interface LineaBorrador {
  producto: Producto;
  /** Lo que se ha escrito, tal cual: se convierte y se valida al guardar. */
  cantidad: string;
}

/** Lo que se envía. Todos los intentos de un pedido son idénticos (§9.1). */
export interface Envio {
  peticion: PeticionPedido;
  correlationId: string;
  intentos: number;
}

export type Resultado =
  | { tipo: 'registrado'; pedido: Pedido }
  | { tipo: 'rechazado'; problema: Problema }
  /** Puede haber llegado o no: solo se puede repetir igual. `esperaMs` es lo que pide el servidor (`Retry-After`). */
  | { tipo: 'sin-confirmar'; problema: Problema; esperaMs: number };

/** Hace un intento de `POST /pedidos` y dice qué se sabe del pedido (contrato §6.3). */
@Service()
export class EnvioPedidos {
  private readonly http = inject(HttpClient);

  async enviar({ peticion, correlationId, intentos }: Envio): Promise<Resultado> {
    try {
      const pedido = await firstValueFrom(
        this.http.post<Pedido>(`${API}/pedidos`, peticion, {
          headers: { 'X-Correlation-Id': correlationId, 'X-Intento': `${intentos}` },
        }),
      );
      return { tipo: 'registrado', pedido };
    } catch (error) {
      const problema = aProblema(error);
      const respuesta = error instanceof HttpErrorResponse ? error : null;
      if (respuesta && RECHAZO_DEFINITIVO.includes(respuesta.status)) {
        return { tipo: 'rechazado', problema };
      }
      const segundos = Number(respuesta?.headers.get('Retry-After'));
      return { tipo: 'sin-confirmar', problema, esperaMs: segundos > 0 ? segundos * 1000 : 0 };
    }
  }
}

export function aEnvio(cliente: ResumenCliente, lineas: LineaBorrador[]): Envio {
  return {
    peticion: {
      idOrigen: crypto.randomUUID(),
      clienteId: cliente.id,
      fechaCreacionCliente: new Date().toISOString(),
      lineas: lineas.map(({ producto, cantidad }) => ({
        productoId: producto.id,
        cantidad: Number(cantidad),
      })),
    },
    correlationId: crypto.randomUUID(),
    intentos: 0,
  };
}
