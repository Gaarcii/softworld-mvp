package com.softworld.backend.compartido.error;

import java.net.URI;
import java.util.Locale;

import org.springframework.http.HttpStatus;

/**
 * Catálogo de errores de la API (contrato §8). Cada código tiene siempre el mismo estado HTTP y el mismo título.
 */
public enum CodigoError {

	DATOS_NO_VALIDOS(HttpStatus.BAD_REQUEST, "Hay datos que no son válidos"),
	PARAMETRO_NO_VALIDO(HttpStatus.BAD_REQUEST, "La búsqueda no es válida"),
	NO_AUTENTICADO(HttpStatus.UNAUTHORIZED, "Tienes que iniciar sesión"),
	CREDENCIALES_INCORRECTAS(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos"),
	ACCESO_DENEGADO(HttpStatus.FORBIDDEN, "No tienes permiso para esta operación"),
	CLIENTE_NO_ENCONTRADO(HttpStatus.NOT_FOUND, "No se encuentra el cliente"),
	PRODUCTO_NO_ENCONTRADO(HttpStatus.NOT_FOUND, "No se encuentra el producto"),
	PEDIDO_NO_ENCONTRADO(HttpStatus.NOT_FOUND, "No se encuentra el pedido"),
	RECURSO_NO_ENCONTRADO(HttpStatus.NOT_FOUND, "La dirección no existe"),
	METODO_NO_PERMITIDO(HttpStatus.METHOD_NOT_ALLOWED, "Operación no permitida"),
	ID_ORIGEN_REUTILIZADO(HttpStatus.CONFLICT, "El identificador ya se usó para otro pedido"),
	STOCK_INSUFICIENTE(HttpStatus.CONFLICT, "No hay stock suficiente"),
	TRANSICION_NO_PERMITIDA(HttpStatus.CONFLICT, "El pedido ya no admite esta acción"),
	CLIENTE_NO_VALIDO(HttpStatus.UNPROCESSABLE_CONTENT, "El cliente no está disponible"),
	PRODUCTO_NO_VALIDO(HttpStatus.UNPROCESSABLE_CONTENT, "El producto no está disponible"),
	DEMASIADAS_PETICIONES(HttpStatus.TOO_MANY_REQUESTS, "Demasiadas peticiones"),
	ERROR_INTERNO(HttpStatus.INTERNAL_SERVER_ERROR, "Ha ocurrido un error"),
	SERVICIO_NO_DISPONIBLE(HttpStatus.SERVICE_UNAVAILABLE, "El servicio no está disponible");

	private static final String BASE_TIPO = "https://softworld.example/errores/";

	private final HttpStatus estado;
	private final String titulo;

	CodigoError(HttpStatus estado, String titulo) {
		this.estado = estado;
		this.titulo = titulo;
	}

	public HttpStatus getEstado() {
		return estado;
	}

	public String getTitulo() {
		return titulo;
	}

	/** Identificador del tipo de error: {@code STOCK_INSUFICIENTE} es {@code .../errores/stock-insuficiente}. */
	public URI getTipo() {
		return URI.create(BASE_TIPO + name().toLowerCase(Locale.ROOT).replace('_', '-'));
	}

}
