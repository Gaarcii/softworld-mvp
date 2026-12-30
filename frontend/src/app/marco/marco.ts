import { Component, computed, ElementRef, inject, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter, pairwise } from 'rxjs';
import { LISTA_SECCIONES } from '../nucleo/secciones';
import { Sesion } from '../nucleo/sesion';
import { BorradorPedido } from '../pedidos/borrador-pedido';
import { ColaPedidos } from '../pedidos/cola-pedidos';

/** Marco común de las pantallas con sesión: cabecera, menú según el rol y contenido. */
@Component({
  selector: 'app-marco',
  imports: [RouterLink, RouterLinkActive, RouterOutlet],
  templateUrl: './marco.html',
  styleUrl: './marco.scss',
})
export class Marco {
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);
  private readonly contenido = viewChild.required<ElementRef<HTMLElement>>('contenido');

  protected readonly usuario = this.sesion.usuario;
  protected readonly secciones = computed(() =>
    LISTA_SECCIONES.filter((seccion) => this.sesion.tieneAlguno(seccion.roles)),
  );

  /** Se ve en todas las pantallas: nadie debería cerrar la app creyendo que un pedido ha llegado (REQ-04). */
  protected readonly sinSincronizar = inject(ColaPedidos).sinSincronizar;

  constructor() {
    inject(BorradorPedido); // Al entrar en la app, no en su pantalla: puede tener un envío que retomar.

    // Al cambiar de página, el foco pasa al contenido: si no, el teclado y el lector de pantalla se quedan en el menú.
    // Un cambio solo de filtros en la URL no mueve el foco.
    this.router.events
      .pipe(
        filter((evento) => evento instanceof NavigationEnd),
        pairwise(),
        filter(([antes, ahora]) => sinParametros(antes) !== sinParametros(ahora)),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.irAlContenido());
  }

  protected irAlContenido(): void {
    this.contenido().nativeElement.focus();
  }

  protected salir(): void {
    this.sesion.cerrar();
    void this.router.navigate(['/acceso']);
  }
}

function sinParametros(evento: NavigationEnd): string {
  return evento.urlAfterRedirects.split(/[?#]/)[0];
}
