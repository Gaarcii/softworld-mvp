package com.softworld.backend.compartido.registro;

import org.slf4j.event.Level;

/** Eventos del log y su nivel (contrato §10). */
public enum Evento {

	/** Una operación que cambia datos y no tiene un evento propio, como un login correcto. */
	PETICION(Level.INFO),
	PEDIDO_CREADO(Level.INFO),
	RESERVA_CONFIRMADA(Level.INFO),
	RESERVA_RECHAZADA(Level.INFO),
	REENVIO_ABSORBIDO(Level.INFO),
	STOCK_INSUFICIENTE(Level.WARN),
	TRANSICION_NO_PERMITIDA(Level.WARN),
	ACCESO_DENEGADO(Level.WARN),
	LOGIN_FALLIDO(Level.WARN),
	LIMITE_SUPERADO(Level.WARN),
	ID_ORIGEN_REUTILIZADO(Level.ERROR),
	ERROR_INTERNO(Level.ERROR),
	SERVICIO_NO_DISPONIBLE(Level.ERROR);

	private final Level nivel;

	Evento(Level nivel) {
		this.nivel = nivel;
	}

	Level getNivel() {
		return nivel;
	}

}
