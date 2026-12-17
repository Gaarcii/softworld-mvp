package com.softworld.backend.compartido.web;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/**
 * Respuesta paginada común de la API (contrato §3): {@code contenido}, {@code pagina} (desde 0), {@code tamano},
 * {@code totalElementos} y {@code totalPaginas}.
 *
 * @param <T> tipo de cada elemento de la página
 */
public record Pagina<T>(List<T> contenido, int pagina, int tamano, long totalElementos, int totalPaginas) {

	/** Tamaño de página si la petición no lo indica (contrato §3). */
	public static final int TAMANO_POR_DEFECTO = 20;

	/** Tamaño máximo de página (contrato §3). */
	public static final int TAMANO_MAXIMO = 100;

	/** Convierte una página de Spring Data, transformando cada elemento (por ejemplo, de entidad a DTO). */
	public static <E, T> Pagina<T> de(Page<E> page, Function<E, T> conversion) {
		return new Pagina<>(page.getContent().stream().map(conversion).toList(), page.getNumber(), page.getSize(),
				page.getTotalElements(), page.getTotalPages());
	}

}
