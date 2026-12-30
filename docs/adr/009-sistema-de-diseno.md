# ADR-009: Sistema de diseño propio en un solo archivo

- Estado: Aceptada
- Fecha: 2026-12-30
- Requisitos relacionados: R4-08, REQ-09
- Relacionado: ADR-002, ADR-007

## Contexto
Las pantallas de HU-01, HU-06 y métricas repetían colores, listas y tarjetas, cada una en su `.scss`. Faltan por hacer la
bandeja del almacén (HU-02) y el prototipo, y todo tiene que parecer la misma aplicación y cumplir R4-08.

## Decisiones

### 1. Un archivo con todas las piezas: `frontend/src/sistema-diseno.scss`
Reúne las variables (letra, colores, medidas), los iconos y las clases comunes: botones, campos, avisos, etiquetas, tarjetas,
portadas, tablas y escenas. Empieza con un índice, y cada apartado explica cómo se usan sus piezas. El `.scss` de cada pantalla
solo coloca y usa las variables.

Alternativas descartadas: Angular Material y Bootstrap. Añaden una dependencia y su propio aspecto para pocas pantallas, y
obligarían a rehacer plantillas que ya están probadas.

### 2. Los colores salen del logo
Los logos de `frontend/public/logos/` son de Solutions Software S.A., la empresa del equipo. Los tres azules del símbolo dan
el marco oscuro, los títulos, y el foco y la sección activa del menú. El azul vivo (`#0c74e6`) no llega a 4,5:1 sobre el fondo,
así que los botones y enlaces usan `#0b5bb5`, un tono intermedio. El contraste de cada color está anotado junto a su variable.

### 3. El estado se pinta en un solo sitio
Con `[attr.data-estado]="pedido.estado"`, una pieza toma el color y el signo de ese estado: etiqueta, portada, historial o
barra de métricas. El color nunca es la única pista: siempre van texto y signo. Los tres tonos se distinguen con daltonismo.

### 4. La letra y los dibujos van con la aplicación
- **Letra:** Figtree, la más parecida a la del logo, con licencia libre (`public/fuentes/`).
- **Dibujos:** seis SVG propios en `public/ilustraciones/`, con el ángulo de las cintas del símbolo y los colores de la marca.
  Cuentan el recorrido del pedido: el móvil, el almacén y la caja, cerrada o abierta según el resultado.

El service worker los guarda, así que la aplicación se ve igual sin conexión. Alternativas descartadas: Google Fonts (una
petición a un tercero, que sin conexión falla) y una colección de ilustraciones (otra licencia y otro estilo).

### 5. El menú cambia de sitio según el espacio
A un lado en el ordenador, estrecho en la tableta y abajo en el móvil, al alcance del pulgar, porque el comercial trabaja con
él. Con el texto muy ampliado o la pantalla muy baja, pasa a la cabecera para no tapar el contenido. Las medidas de estos
cambios van en `em`: cuentan el tamaño del texto, no solo el de la pantalla.

### 6. Los iconos de la PWA se generan con un script
`scripts/generar-iconos.py` recorta y reduce los logos sin deformarlos. Los iconos llevan fondo blanco y el símbolo dentro del
círculo central del 80 %, que es lo que ningún móvil recorta («maskable»).

## Consecuencias
- (+) Cambiar un color o un botón es cambiar una línea, y una pantalla nueva se monta con piezas ya comprobadas.
- (+) Sin dependencias nuevas en la aplicación.
- (−) Las clases son globales: al cambiar una hay que mirar todas las pantallas.
- (−) La accesibilidad se ha revisado a mano con axe-core, teclado, texto al 200 % y alto contraste. Las pruebas automáticas
  siguen pendientes (Playwright).
