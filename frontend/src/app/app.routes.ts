import { Routes } from '@angular/router';
import { exigeRol, exigeSesion, exigeSinSesion, redirigeAInicio } from './nucleo/guardas';
import { SECCIONES, Seccion } from './nucleo/secciones';
import { EnConstruccion } from './paginas/en-construccion';

/** Lo que comparten todas las rutas de una sección: dirección, título y roles. */
const ruta = (seccion: Seccion) => ({
  path: seccion.ruta,
  title: seccion.titulo,
  canActivate: [exigeRol(seccion)],
});

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: redirigeAInicio },
  {
    path: 'acceso',
    title: 'Entrar',
    canActivate: [exigeSinSesion],
    loadComponent: () => import('./acceso/acceso').then((m) => m.Acceso),
  },
  {
    path: '',
    canActivate: [exigeSesion],
    loadComponent: () => import('./marco/marco').then((m) => m.Marco),
    children: [
      { ...ruta(SECCIONES.bandeja), component: EnConstruccion },
      {
        ...ruta(SECCIONES.clientes),
        loadComponent: () => import('./clientes/busqueda-clientes').then((m) => m.BusquedaClientes),
      },
      {
        ...ruta(SECCIONES.clientes),
        path: 'clientes/:id',
        title: 'Ficha de cliente',
        loadComponent: () => import('./clientes/ficha-cliente').then((m) => m.FichaCliente),
      },
      {
        ...ruta(SECCIONES.nuevoPedido),
        loadComponent: () => import('./pedidos/nuevo-pedido').then((m) => m.NuevoPedido),
      },
      {
        ...ruta(SECCIONES.pedidos),
        loadComponent: () => import('./pedidos/lista-pedidos').then((m) => m.ListaPedidos),
      },
      {
        ...ruta(SECCIONES.pedidos),
        path: 'pedidos/:id',
        title: 'Detalle de pedido',
        loadComponent: () => import('./pedidos/detalle-pedido').then((m) => m.DetallePedido),
      },
      {
        ...ruta(SECCIONES.metricas),
        loadComponent: () => import('./operacion/metricas').then((m) => m.Metricas),
      },
      {
        path: 'sin-permiso',
        title: 'Sin acceso',
        loadComponent: () => import('./paginas/sin-permiso').then((m) => m.SinPermiso),
      },
      {
        path: '**',
        title: 'Página no encontrada',
        loadComponent: () => import('./paginas/no-encontrada').then((m) => m.NoEncontrada),
      },
    ],
  },
];
