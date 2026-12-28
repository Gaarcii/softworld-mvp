import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { iniciarSesion, prepararApp, problema } from '../pruebas';

const TALLERES = { id: 'CLI-0007', nombre: 'Talleres Ficticios del Norte', estado: 'ACTIVO' };
const FICHA = { ...TALLERES, contacto: { telefono: '600000007', email: 'cli7@example.com' } };

describe('Clientes', () => {
  let servidor: HttpTestingController;
  let harness: RouterTestingHarness;
  let pagina: HTMLElement;

  beforeEach(() => {
    servidor = prepararApp();
    iniciarSesion(servidor, ['COMERCIAL']);
  });
  afterEach(() => {
    servidor.verify();
    pagina.remove();
  });

  const abrir = async (ruta: string) => {
    harness = await RouterTestingHarness.create(ruta);
    pagina = harness.fixture.nativeElement as HTMLElement;
    document.body.append(pagina);
  };
  // Mientras hay una petición sin responder, whenStable() no termina: por eso se espera a que llegue.
  const peticion = (url: string) => vi.waitFor(() => servidor.expectOne(url));
  const responder = async (url: string, cuerpo: object, status = 200) => {
    (await peticion(url)).flush(cuerpo, { status, statusText: 'Respuesta' });
    await harness.fixture.whenStable();
  };
  const resultados = (contenido: object[], total = contenido.length, numero = 0) => ({
    contenido,
    pagina: numero,
    tamano: 20,
    totalElementos: total,
    totalPaginas: Math.ceil(total / 20),
  });
  const buscar = async (texto: string) => {
    const campo = pagina.querySelector<HTMLInputElement>('#q')!;
    campo.value = texto;
    campo.dispatchEvent(new Event('input'));
    pagina.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
  };
  const boton = (texto: string) =>
    Array.from(pagina.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto);
  const estado = () => pagina.querySelector('main [role=status]')?.textContent?.trim();
  const alerta = () => pagina.querySelector('main [role=alert]')?.textContent?.trim();
  const url = () => TestBed.inject(Router).url;

  describe('búsqueda', () => {
    it('no pide nada hasta que se busca', async () => {
      await abrir('/clientes');

      servidor.expectNone(() => true);
      expect(estado()).toBe('');
    });

    it('busca sin los espacios de los extremos y enseña nombre y código', async () => {
      await abrir('/clientes');
      await buscar('  talleres ');
      const otro = { ...TALLERES, id: 'CLI-0060' }; // Mismo nombre: solo los distingue el código.
      await responder('/api/v1/clientes?q=talleres&pagina=0', resultados([TALLERES, otro]));

      expect(url()).toBe('/clientes?q=talleres');
      expect(estado()).toBe('2 clientes');
      const enlaces = Array.from(pagina.querySelectorAll('main li a'));
      expect(enlaces.map((enlace) => enlace.getAttribute('href'))).toEqual([
        '/clientes/CLI-0007?q=talleres',
        '/clientes/CLI-0060?q=talleres',
      ]);
      expect(enlaces[1].textContent).toContain('CLI-0060');
    });

    it('con menos de 2 caracteres no llama al servidor y marca el campo', async () => {
      await abrir('/clientes');
      await buscar(' a ');
      await harness.fixture.whenStable();

      const campo = pagina.querySelector('#q')!;
      expect(campo.getAttribute('aria-invalid')).toBe('true');
      expect(pagina.querySelector('#q-error')?.textContent).toBe('Escribe al menos 2 caracteres');
      expect(document.activeElement).toBe(campo);
      servidor.expectNone(() => true);
    });

    it('sin resultados lo explica', async () => {
      await abrir('/clientes?q=zzz');
      await responder('/api/v1/clientes?q=zzz&pagina=0', resultados([]));

      expect(estado()).toContain('No hay clientes activos que coincidan con «zzz»');
    });

    it('pasa de página sin que el teclado pierda su sitio', async () => {
      await abrir('/clientes?q=cliente');
      await responder('/api/v1/clientes?q=cliente&pagina=0', resultados([TALLERES], 21));
      expect(estado()).toBe('21 clientes. Página 1 de 2');
      expect(boton('Anterior')).toBeUndefined();

      boton('Siguiente')!.click();
      await responder('/api/v1/clientes?q=cliente&pagina=1', resultados([TALLERES], 21, 1));

      expect(url()).toBe('/clientes?q=cliente&pagina=1');
      expect(estado()).toBe('21 clientes. Página 2 de 2');
      expect(boton('Siguiente')).toBeUndefined();
      expect(document.activeElement).toBe(pagina.querySelector('main [role=status]'));
    });

    it('una página no válida en la dirección cuenta como la primera', async () => {
      await abrir('/clientes?q=talleres&pagina=abc');

      await responder('/api/v1/clientes?q=talleres&pagina=0', resultados([TALLERES]));
    });

    it('sin conexión lo dice y permite reintentar', async () => {
      await abrir('/clientes?q=talleres');
      (await peticion('/api/v1/clientes?q=talleres&pagina=0')).error(new ProgressEvent('error'));
      await harness.fixture.whenStable();
      expect(alerta()).toContain('No hay conexión');

      boton('Reintentar')!.click();
      await responder('/api/v1/clientes?q=talleres&pagina=0', resultados([TALLERES]));

      expect(alerta()).toBe('');
      expect(estado()).toBe('1 cliente');
    });

    it('buscar otra vez lo mismo repite la petición', async () => {
      await abrir('/clientes?q=talleres');
      await responder('/api/v1/clientes?q=talleres&pagina=0', resultados([]));

      await buscar('talleres');

      await responder('/api/v1/clientes?q=talleres&pagina=0', resultados([TALLERES]));
      expect(estado()).toBe('1 cliente');
    });
  });

  describe('ficha', () => {
    it('enseña los datos y vuelve a la misma búsqueda', async () => {
      await abrir('/clientes/CLI-0007?q=talleres&pagina=1');
      await responder('/api/v1/clientes/CLI-0007', FICHA);

      expect(pagina.querySelector('h1')?.textContent).toBe('Talleres Ficticios del Norte');
      expect(pagina.querySelector('a[href="tel:600000007"]')).not.toBeNull();
      expect(pagina.querySelector('a[href="mailto:cli7@example.com"]')).not.toBeNull();
      expect(pagina.querySelector('main .aviso')).toBeNull();
      expect(pagina.querySelector('main a')?.getAttribute('href')).toBe(
        '/clientes?q=talleres&pagina=1',
      );
    });

    it('avisa si está inactivo y admite que falte el contacto', async () => {
      await abrir('/clientes/CLI-0013');
      await responder('/api/v1/clientes/CLI-0013', {
        ...FICHA,
        id: 'CLI-0013',
        estado: 'INACTIVO',
        contacto: { telefono: null, email: null },
      });

      expect(pagina.querySelector('main .aviso')?.textContent).toContain('inactivo');
      expect(pagina.querySelector('dl')?.textContent).toContain('Sin teléfono');
      expect(pagina.querySelector('dl')?.textContent).toContain('Sin correo');
    });

    it('si no existe, enseña el mensaje del servidor y no propone reintentar', async () => {
      await abrir('/clientes/CLI-9999');
      await responder(
        '/api/v1/clientes/CLI-9999',
        problema('CLIENTE_NO_ENCONTRADO', 'No encontramos ese cliente.'),
        404,
      );

      expect(alerta()).toBe('No encontramos ese cliente.');
      expect(boton('Reintentar')).toBeUndefined();
    });
  });
});
