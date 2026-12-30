package com.softworld.backend.compartido.error;

import java.util.List;
import java.util.Map;

import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** Controlador que solo existe en los tests: provoca cada tipo de error para {@link ManejadorErroresTest}. */
@RestController
@RequestMapping("/pruebas/errores")
class ControladorPruebaErrores {

	record Datos(@NotBlank(message = "Escribe un nombre") String nombre,
			@Min(value = 1, message = "La cantidad mínima es 1") int cantidad) {
	}

	@GetMapping("/pedido")
	void pedidoQueNoExiste() {
		throw new ErrorDeNegocio(CodigoError.PEDIDO_NO_ENCONTRADO, "No encontramos ese pedido. Revisa el código.");
	}

	@GetMapping("/stock")
	void sinStock() {
		throw new ErrorDeNegocio(CodigoError.STOCK_INSUFICIENTE, "Reduce la cantidad y vuelve a enviar el pedido.",
				Map.of("lineas", List.of(Map.of("productoId", "PRD-0051", "solicitado", 2, "disponible", 0))));
	}

	@GetMapping("/inesperado")
	void inesperado() {
		throw new IllegalStateException("SELECT contrasena_hash FROM usuario");
	}

	@GetMapping("/sin-base-de-datos")
	void sinBaseDeDatos() {
		throw new CannotCreateTransactionException("Connection to localhost:5433 refused");
	}

	@PostMapping("/datos")
	void datos(@Valid @RequestBody Datos datos) {
	}

	@GetMapping("/parametro")
	void parametro(@RequestParam @Min(0) int pagina) {
	}

}
