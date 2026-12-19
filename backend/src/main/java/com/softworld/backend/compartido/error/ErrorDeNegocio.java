package com.softworld.backend.compartido.error;

import java.util.Map;

/**
 * Error previsto en el contrato (§8) que lanza cualquier módulo: un pedido que no existe, stock insuficiente...
 *
 * <p>El mensaje lo lee la persona usuaria: dice qué ha pasado y qué puede hacer. No debe incluir trazas, SQL ni datos
 * de otros usuarios.
 */
public class ErrorDeNegocio extends RuntimeException {

	private final CodigoError codigo;
	private final transient Map<String, Object> datosExtra;

	public ErrorDeNegocio(CodigoError codigo, String mensaje) {
		this(codigo, mensaje, Map.of());
	}

	/** @param datosExtra campos propios de ese error, como {@code lineas} en {@code STOCK_INSUFICIENTE} */
	public ErrorDeNegocio(CodigoError codigo, String mensaje, Map<String, Object> datosExtra) {
		super(mensaje);
		this.codigo = codigo;
		this.datosExtra = Map.copyOf(datosExtra);
	}

	public CodigoError getCodigo() {
		return codigo;
	}

	public Map<String, Object> getDatosExtra() {
		return datosExtra;
	}

}
