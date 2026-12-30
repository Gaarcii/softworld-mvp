import { HttpClient } from '@angular/common/http';
import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { iniciarSesion, prepararApp, problema } from '../pruebas';
import { Sesion } from './sesion';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
const NO_AUTENTICADO = problema('NO_AUTENTICADO', 'Tu sesión no es válida o ha caducado.');

describe('apiInterceptor', () => {
  let servidor: HttpTestingController;
  let http: HttpClient;

  beforeEach(() => {
    servidor = prepararApp();
    http = TestBed.inject(HttpClient);
  });

  afterEach(() => servidor.verify());

  it('añade las cabeceras del contrato y el tiempo máximo de espera', () => {
    iniciarSesion(servidor, ['COMERCIAL']);

    http.get('/api/v1/clientes').subscribe();

    const { request } = servidor.expectOne('/api/v1/clientes');
    expect(request.headers.get('Authorization')).toBe('Bearer token-de-prueba');
    expect(request.headers.get('X-Correlation-Id')).toMatch(UUID);
    expect(request.headers.get('X-Version-Cliente')).toMatch(/^\d+\.\d+\.\d+$/);
    expect(request.timeout).toBe(10_000);
    expect(request.headers.has('ngsw-bypass')).toBe(true);
  });

  it('respeta el identificador de correlación de quien reintenta', () => {
    http.get('/api/v1/salud', { headers: { 'X-Correlation-Id': 'propio' } }).subscribe();

    const { request } = servidor.expectOne('/api/v1/salud');
    expect(request.headers.get('X-Correlation-Id')).toBe('propio');
    expect(request.headers.has('Authorization')).toBe(false);
  });

  it('no envía el token fuera de la API', () => {
    iniciarSesion(servidor, ['COMERCIAL']);

    http.get('https://otro.example/api/v1/datos').subscribe();

    const { request } = servidor.expectOne('https://otro.example/api/v1/datos');
    expect(request.headers.has('Authorization')).toBe(false);
  });

  it('si el servidor rechaza el token, cierra la sesión y recuerda la página', async () => {
    iniciarSesion(servidor, ['COMERCIAL']);
    await RouterTestingHarness.create('/nuevo-pedido?estado=CONFIRMADO');

    http.get('/api/v1/pedidos').subscribe({ error: () => undefined });
    servidor
      .expectOne('/api/v1/pedidos')
      .flush(NO_AUTENTICADO, { status: 401, statusText: 'Unauthorized' });
    await vi.waitFor(() => expect(TestBed.inject(Router).url).toContain('/acceso'));

    expect(TestBed.inject(Sesion).iniciada()).toBe(false);
    expect(TestBed.inject(Router).parseUrl(TestBed.inject(Router).url).queryParams).toEqual({
      volver: '/nuevo-pedido?estado=CONFIRMADO',
      caducada: 'true',
    });
  });

  it('un 401 atrasado de la sesión anterior no cierra la nueva', () => {
    iniciarSesion(servidor, ['COMERCIAL'], 'viejo');
    http.get('/api/v1/pedidos').subscribe({ error: () => undefined });
    const atrasada = servidor.expectOne('/api/v1/pedidos');
    iniciarSesion(servidor, ['COMERCIAL'], 'nuevo');

    atrasada.flush(NO_AUTENTICADO, { status: 401, statusText: 'Unauthorized' });

    expect(TestBed.inject(Sesion).token()).toBe('nuevo');
  });
});
