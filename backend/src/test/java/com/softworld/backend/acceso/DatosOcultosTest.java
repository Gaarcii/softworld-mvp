package com.softworld.backend.acceso;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** Contraseñas, tokens y clave de firma no aparecen al escribir estos objetos en un log (R4-06, R4-10). */
class DatosOcultosTest {

	@Test
	void ningunToStringEnsenaSecretos() {
		UsuarioAutenticado usuario = new UsuarioAutenticado("USR-003", "Comercial 03", Set.of(Rol.COMERCIAL));

		assertThat(new PeticionLogin("comercial03", "secreto").toString()).doesNotContain("secreto", "comercial03");
		assertThat(new RespuestaLogin("secreto", Instant.now(), usuario).toString()).doesNotContain("secreto",
				"Comercial 03");
		assertThat(new PropiedadesJwt("secreto", Duration.ofMinutes(30)).toString()).doesNotContain("secreto");
	}

}
