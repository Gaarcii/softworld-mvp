import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { prepararApp, problema, respuestaLogin } from '../pruebas';

describe('Acceso', () => {
  let servidor: HttpTestingController;
  let harness: RouterTestingHarness;
  let pagina: HTMLElement;

  beforeEach(() => (servidor = prepararApp()));
  afterEach(() => servidor.verify());

  const abrir = async (ruta = '/acceso') => {
    harness = await RouterTestingHarness.create(ruta);
    pagina = harness.fixture.nativeElement as HTMLElement;
    document.body.append(pagina); // Sin estar en el documento, un campo no puede recibir el foco.
  };
  const campo = (id: string) => pagina.querySelector<HTMLInputElement>(`#${id}`)!;
  const escribir = (id: string, valor: string) => {
    campo(id).value = valor;
    campo(id).dispatchEvent(new Event('input'));
  };
  const enviar = async (usuario = 'comercial03', contrasena = 'clave-ficticia') => {
    escribir('usuario', usuario);
    escribir('contrasena', contrasena);
    pagina.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    await harness.fixture.whenStable();
  };
  const responder = async (status: number, cuerpo: object) => {
    servidor.expectOne('/api/v1/auth/login').flush(cuerpo, { status, statusText: 'Error' });
    await harness.fixture.whenStable();
  };
  const alerta = () => pagina.querySelector('[role=alert]')?.textContent?.trim();

  it('envía los datos y lleva a la página de inicio del rol', async () => {
    await abrir();
    await enviar();

    const peticion = servidor.expectOne('/api/v1/auth/login');
    expect(peticion.request.body).toEqual({
      usuario: 'comercial03',
      contrasena: 'clave-ficticia',
    });
    peticion.flush(respuestaLogin(['COMERCIAL']));

    await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/clientes'));
  });

  it('avisa de que la sesión caducó y, al entrar, vuelve a la página anterior', async () => {
    await abrir('/acceso?volver=%2Fnuevo-pedido%3Festado%3DCONFIRMADO&caducada=true');
    expect(alerta()).toContain('Tu sesión ha caducado');

    await enviar();
    servidor.expectOne('/api/v1/auth/login').flush(respuestaLogin(['COMERCIAL']));

    await vi.waitFor(() =>
      expect(TestBed.inject(Router).url).toBe('/nuevo-pedido?estado=CONFIRMADO'),
    );
  });

  it('con campos vacíos no llama al servidor, los marca y lleva el foco al primero', async () => {
    await abrir();
    await enviar('  ', '');

    expect(campo('usuario').getAttribute('aria-invalid')).toBe('true');
    const descripcion = campo('usuario').getAttribute('aria-describedby')!;
    expect(pagina.querySelector(`#${descripcion}`)?.textContent).toBe('Escribe tu usuario');
    expect(campo('contrasena').getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(campo('usuario'));
  });

  it('con credenciales incorrectas lo explica, borra la contraseña y conserva el usuario', async () => {
    await abrir();
    await enviar();
    await responder(401, problema('CREDENCIALES_INCORRECTAS', 'Revisa tus datos de acceso.'));

    expect(alerta()).toBe('Revisa tus datos de acceso.');
    expect(campo('usuario').value).toBe('comercial03');
    expect(campo('contrasena').value).toBe('');
    expect(document.activeElement).toBe(campo('contrasena'));
    expect(TestBed.inject(Router).url).toBe('/acceso');
  });

  it('con demasiados intentos enseña el mensaje del servidor', async () => {
    await abrir();
    await enviar();
    await responder(429, problema('DEMASIADAS_PETICIONES', 'Espera unos minutos.'));

    expect(alerta()).toBe('Espera unos minutos.');
  });

  it('sin conexión lo dice y permite volver a intentarlo', async () => {
    await abrir();
    await enviar();
    servidor.expectOne('/api/v1/auth/login').error(new ProgressEvent('error'));
    await harness.fixture.whenStable();
    expect(alerta()).toContain('No hay conexión');

    await enviar();
    servidor.expectOne('/api/v1/auth/login');
  });

  it('pulsar dos veces envía una sola petición', async () => {
    await abrir();
    await enviar();
    pagina.querySelector<HTMLButtonElement>('button[type=submit]')!.click();

    servidor.expectOne('/api/v1/auth/login');
  });
});
