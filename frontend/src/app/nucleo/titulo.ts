import { inject, Service } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterStateSnapshot, TitleStrategy } from '@angular/router';

/** Título de la pestaña: «Clientes · SoftWorld». Un lector de pantalla lo lee al cambiar de página (R4-08). */
@Service()
export class TituloPagina extends TitleStrategy {
  private readonly title = inject(Title);

  override updateTitle(estado: RouterStateSnapshot): void {
    const titulo = this.buildTitle(estado);
    this.title.setTitle(titulo ? `${titulo} · SoftWorld` : 'SoftWorld');
  }
}
