import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Rol } from './nucleo/usuario';
import { iniciarSesion, prepararApp } from './pruebas';

describe('Navegación según la sesión y el rol', () => {
  let servidor: HttpTestingController;

  beforeEach(() => (servidor = prepararApp()));

  const url = () => TestBed.inject(Router).url;
  const abrir = async (ruta: string) =>
    (await RouterTestingHarness.create(ruta)).fixture.nativeElement as HTMLElement;

  it('sin sesión, pide entrar y recuerda la página', async () => {
    await abrir('/pedidos');

    expect(url()).toBe('/acceso?volver=%2Fpedidos');
  });

  it('sin sesión, la página de inicio lleva al acceso', async () => {
    await abrir('/');

    expect(url()).toBe('/acceso');
  });

  // Matriz de permisos del contrato (§4.3).
  it.each<[Rol, string, string[]]>([
    ['COMERCIAL', '/clientes', ['Clientes', 'Nuevo pedido', 'Pedidos']],
    ['ALMACEN', '/bandeja', ['Bandeja de reservas', 'Pedidos']],
    ['ADMINISTRACION', '/clientes', ['Clientes', 'Pedidos']],
    ['SOPORTE', '/clientes', ['Clientes', 'Pedidos']],
    ['OPERACION', '/metricas', ['Métricas']],
  ])('%s empieza en %s y solo ve su menú', async (rol, inicio, menu) => {
    iniciarSesion(servidor, [rol]);

    const pagina = await abrir('/');

    expect(url()).toBe(inicio);
    const enlaces = Array.from(pagina.querySelectorAll('nav a'));
    expect(enlaces.map((enlace) => enlace.textContent?.trim())).toEqual(menu);
    expect(pagina.querySelector('[aria-current="page"]')?.textContent?.trim()).toBe(menu[0]);
    expect(TestBed.inject(Title).getTitle()).toBe(`${menu[0]} · SoftWorld`);
  });

  it('un comercial que escribe la dirección de la bandeja no entra', async () => {
    iniciarSesion(servidor, ['COMERCIAL']);

    const pagina = await abrir('/bandeja');

    expect(url()).toBe('/sin-permiso');
    expect(pagina.querySelector('h1')?.textContent).toBe('No tienes acceso a esta página');
  });

  it('un usuario sin ningún rol ve la página sin permiso, sin bucles', async () => {
    iniciarSesion(servidor, []);

    await abrir('/');

    expect(url()).toBe('/sin-permiso');
  });

  it('con la sesión iniciada, el acceso lleva al inicio', async () => {
    iniciarSesion(servidor, ['ALMACEN']);

    await abrir('/acceso');

    expect(url()).toBe('/bandeja');
  });

  it('una dirección que no existe muestra la página no encontrada', async () => {
    iniciarSesion(servidor, ['COMERCIAL']);

    const pagina = await abrir('/no-existe');

    expect(pagina.querySelector('h1')?.textContent).toBe('No encontramos esta página');
  });

  it('al salir, cierra la sesión y vuelve al acceso', async () => {
    iniciarSesion(servidor, ['COMERCIAL']);
    const pagina = await abrir('/clientes');

    pagina.querySelector<HTMLButtonElement>('header button')!.click();

    await vi.waitFor(() => expect(url()).toBe('/acceso'));
    await TestBed.inject(Router).navigateByUrl('/clientes');
    expect(url()).toBe('/acceso?volver=%2Fclientes');
  });

  it('al cambiar de página, el foco pasa al contenido', async () => {
    iniciarSesion(servidor, ['COMERCIAL']);
    const harness = await RouterTestingHarness.create('/clientes');
    const pagina = harness.fixture.nativeElement as HTMLElement;
    document.body.append(pagina);

    await harness.navigateByUrl('/pedidos');

    expect(document.activeElement).toBe(pagina.querySelector('main'));
  });
});
