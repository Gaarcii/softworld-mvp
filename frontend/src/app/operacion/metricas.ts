import { DatePipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import { Component, computed } from '@angular/core';
import { API } from '../nucleo/api';
import { aProblema } from '../nucleo/problema';
import { EstadoPedido, NOMBRE_CORTO_ESTADO } from '../pedidos/pedido';

/** Respuesta de `GET /operacion/metricas` (contrato §7.8). */
interface DatosMetricas {
  generadoEn: string;
  /** Último arranque del servicio, cuando los contadores se pusieron a cero. */
  contandoDesde: string;
  pedidosPorEstado: Record<EstadoPedido, number>;
  pedidosDuplicados: number;
  reenviosAbsorbidos: number;
  pedidosPendientesMasDe30Min: number;
  erroresSincronizacionUltimaHora: number;
  errores5xxUltimaHora: number;
  /** Nulas si no ha habido ninguna petición en la última hora. */
  latenciaP95CrearPedidoMs: number | null;
  latenciaP95ConsultarPedidoMs: number | null;
}

/** Métricas del flujo de pedidos (paso 7 de la demo). Solo enseña lo último que ha respondido el servidor. */
@Component({
  selector: 'app-metricas',
  imports: [DatePipe],
  templateUrl: './metricas.html',
  styleUrl: './metricas.scss',
})
export class Metricas {
  protected readonly metricas = httpResource<DatosMetricas>(() => `${API}/operacion/metricas`);
  protected readonly problema = computed(() => {
    const error = this.metricas.error();
    return error ? aProblema(error) : null;
  });

  protected readonly estados = Object.entries(NOMBRE_CORTO_ESTADO) as [EstadoPedido, string][];

  protected enMs(tiempo: number | null): string {
    return tiempo === null ? 'Sin datos' : `${tiempo} ms`;
  }
}
