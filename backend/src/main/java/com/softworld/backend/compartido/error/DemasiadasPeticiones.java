package com.softworld.backend.compartido.error;

import java.time.Duration;

/** Se ha superado un límite de uso (contrato §4.4). La respuesta indica en {@code Retry-After} cuánto hay que esperar. */
public class DemasiadasPeticiones extends ErrorDeNegocio {

	private final Duration espera;

	public DemasiadasPeticiones(String mensaje, Duration espera) {
		super(CodigoError.DEMASIADAS_PETICIONES, mensaje);
		this.espera = espera;
	}

	/** Espera en segundos, redondeada hacia arriba: quien espera ese tiempo no vuelve a encontrarse el límite. */
	public long getSegundosDeEspera() {
		return espera.plusSeconds(1).minusNanos(1).toSeconds();
	}

}
