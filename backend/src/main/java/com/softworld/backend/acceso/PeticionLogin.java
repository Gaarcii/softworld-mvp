package com.softworld.backend.acceso;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code POST /auth/login} (contrato §7.2). */
record PeticionLogin(
		@NotBlank(message = "Escribe tu usuario")
		@Size(max = 50, message = "El usuario no puede tener más de 50 caracteres") String usuario,
		@NotBlank(message = "Escribe tu contraseña")
		@Size(max = 72, message = "La contraseña no puede tener más de 72 caracteres") String contrasena) {

	/** Sin esto, escribir la petición en un log dejaría la contraseña a la vista (R4-06). */
	@Override
	public String toString() {
		return "PeticionLogin[oculta]";
	}

}
