package com.softworld.backend.acceso;

import java.security.Principal;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Controlador que solo existe en los tests: operaciones con y sin rol para {@link SeguridadTest}. */
@RestController
@RequestMapping("/pruebas/seguridad")
class ControladorPruebaSeguridad {

	/** Cualquiera con un token válido. Devuelve a quién ha reconocido Spring Security. */
	@GetMapping("/yo")
	String yo(Principal principal) {
		return principal.getName();
	}

	@PostMapping("/almacen")
	@PreAuthorize("hasRole('ALMACEN')")
	void soloAlmacen() {
	}

}
