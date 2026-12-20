package com.softworld.backend.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Los datos de contacto no aparecen al escribir la ficha en un log (R4-06, contrato §10). */
class ContactoOcultoTest {

	@Test
	void elToStringDeLaFichaNoEnsenaElContacto() {
		FichaCliente ficha = new FichaCliente("CLI-0007", "Talleres Ficticios",
				new FichaCliente.Contacto("600000000", "taller@cliente.example"), EstadoCliente.ACTIVO);

		assertThat(ficha.toString()).doesNotContain("600000000", "taller@cliente.example");
	}

}
