package com.softworld.backend.acceso;

import java.security.Principal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/** Login y usuario actual (contrato §7.2). */
@RestController
@RequestMapping("/auth")
class ControladorAcceso {

	private final ServicioAcceso servicio;

	ControladorAcceso(ServicioAcceso servicio) {
		this.servicio = servicio;
	}

	@PostMapping("/login")
	RespuestaLogin entrar(@Valid @RequestBody PeticionLogin peticion) {
		return servicio.entrar(peticion);
	}

	/** Cualquier rol: cada persona solo se ve a sí misma. */
	@GetMapping("/yo")
	UsuarioAutenticado yo(Principal principal) {
		return servicio.buscar(principal.getName());
	}

}
