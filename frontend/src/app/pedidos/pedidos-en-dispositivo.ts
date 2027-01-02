import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { BorradorPedido } from './borrador-pedido';
import { ColaPedidos, PedidoEnCola, Sincronizacion } from './cola-pedidos';

const NOMBRE_SINCRONIZACION: Record<Sincronizacion, string> = {
  PENDIENTE: 'Pendiente de enviar',
  COMPLETADO: 'Enviado',
  CONFLICTO: 'No se ha podido registrar',
};

/** Pedidos guardados en el dispositivo y su estado de sincronización (REQ-04, R4-07, contrato §6.3). */
@Component({
  selector: 'app-pedidos-en-dispositivo',
  imports: [DatePipe, RouterLink],
  templateUrl: './pedidos-en-dispositivo.html',
  styleUrl: './pedidos-en-dispositivo.scss',
})
export class PedidosEnDispositivo {
  protected readonly cola = inject(ColaPedidos);
  private readonly borrador = inject(BorradorPedido);
  private readonly router = inject(Router);

  protected readonly nombre = NOMBRE_SINCRONIZACION;
  protected readonly aviso = signal('');

  protected async corregir(pedido: PedidoEnCola): Promise<void> {
    if (await this.borrador.corregir(pedido)) {
      await this.router.navigate(['/nuevo-pedido']);
    } else {
      this.aviso.set('Tienes otro pedido a medias. Guárdalo o vacíalo antes de corregir este.');
    }
  }

  protected async descartar(pedido: PedidoEnCola): Promise<void> {
    const pregunta =
      pedido.sincronizacion === 'PENDIENTE'
        ? 'Este pedido no se enviará, pero puede que ya hubiera llegado al servidor. ¿Descartarlo?'
        : 'Se perderán los datos de este pedido. ¿Descartarlo?';
    if (!confirm(pregunta)) {
      return;
    }
    try {
      await this.cola.quitar(pedido.idOrigen);
      this.aviso.set('Pedido descartado.');
    } catch {
      this.aviso.set('No se ha podido descartar el pedido. Vuelve a intentarlo.');
    }
  }
}
