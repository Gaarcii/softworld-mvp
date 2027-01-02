"""Genera desde los logos originales las imágenes que usa la PWA: acceso, cabecera, iconos y favicon.

Uso, desde la raíz del repo (necesita Pillow: `pip install pillow`):
    python3 scripts/generar-iconos.py

Los originales (`SS.png` y `SSlogo.png`) no se modifican. Solo se recortan los márgenes transparentes y se reduce el
tamaño con la misma proporción.
"""

from math import hypot
from pathlib import Path

from PIL import Image, ImageDraw

PUBLIC = Path(__file__).resolve().parent.parent / "frontend" / "public"
LOGOS = PUBLIC / "logos"

TAMANOS_PWA = (72, 96, 128, 144, 152, 192, 384, 512)
TAMANOS_FAVICON = (16, 32, 48)
# Un icono «maskable» solo tiene garantizado el círculo central del 80 %. Se deja algo más de margen.
DIAMETRO_SEGURO = 0.76


def recortar(nombre: str) -> Image.Image:
    imagen = Image.open(LOGOS / nombre).convert("RGBA")
    return imagen.crop(imagen.getchannel("A").point(lambda a: 255 if a > 8 else 0).getbbox())


def reducir(imagen: Image.Image, alto: float) -> Image.Image:
    ancho = round(imagen.width * alto / imagen.height)
    return imagen.resize((ancho, round(alto)), Image.Resampling.LANCZOS)


def centrar(imagen: Image.Image, fondo: Image.Image) -> Image.Image:
    fondo.alpha_composite(
        imagen, ((fondo.width - imagen.width) // 2, (fondo.height - imagen.height) // 2)
    )
    return fondo


def radio(imagen: Image.Image) -> float:
    """Distancia del centro al píxel visible más lejano: lo que tiene que caber en el círculo seguro."""
    alfa = imagen.getchannel("A").load()
    cx, cy = (imagen.width - 1) / 2, (imagen.height - 1) / 2
    return max(
        hypot(x - cx, y - cy)
        for y in range(imagen.height)
        for x in range(imagen.width)
        if alfa[x, y] > 8
    )


def icono_pwa(simbolo: Image.Image, lado: int) -> Image.Image:
    escala = lado * DIAMETRO_SEGURO / 2 / radio(simbolo)
    fondo = Image.new("RGBA", (lado, lado), "white")  # Opaco: sin fondo, el móvil pone el suyo.
    return centrar(reducir(simbolo, simbolo.height * escala), fondo).convert("RGB")


def icono_favicon(simbolo: Image.Image, lado: int) -> Image.Image:
    # Fondo blanco: la mitad oscura del símbolo no se vería en una pestaña oscura.
    grande = lado * 8
    fondo = Image.new("RGBA", (grande, grande))
    ImageDraw.Draw(fondo).rounded_rectangle((0, 0, grande - 1, grande - 1), grande * 0.18, "white")
    fondo = fondo.resize((lado, lado), Image.Resampling.LANCZOS)
    return centrar(reducir(simbolo, lado * 0.88), fondo)


def main() -> None:
    simbolo = recortar("SSlogo.png")
    reducir(recortar("SS.png"), 384).save(LOGOS / "logo-acceso.png", optimize=True)
    reducir(simbolo, 120).save(LOGOS / "simbolo-cabecera.png", optimize=True)

    for lado in TAMANOS_PWA:
        icono_pwa(simbolo, lado).save(PUBLIC / "icons" / f"icon-{lado}x{lado}.png", optimize=True)

    *resto, mayor = [icono_favicon(simbolo, lado) for lado in TAMANOS_FAVICON]
    mayor.save(
        PUBLIC / "favicon.ico", sizes=[(n, n) for n in TAMANOS_FAVICON], append_images=resto
    )


if __name__ == "__main__":
    main()
