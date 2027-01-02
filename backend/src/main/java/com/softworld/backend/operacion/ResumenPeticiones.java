package com.softworld.backend.operacion;

import java.time.Instant;

/**
 * Lo que sabe {@link ContadorPeticiones} en un momento dado. Todo es de la última hora, salvo {@code reenviosAbsorbidos},
 * que cuenta desde {@code inicio}.
 */
record ResumenPeticiones(Instant inicio, long reenviosAbsorbidos, long erroresSincronizacion, long errores5xx,
		Long latenciaP95CrearPedidoMs, Long latenciaP95ConsultarPedidoMs) {
}
