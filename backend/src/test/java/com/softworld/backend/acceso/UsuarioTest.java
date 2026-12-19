package com.softworld.backend.acceso;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.softworld.backend.TestcontainersConfiguration;

import jakarta.persistence.EntityManager;

/** La entidad {@link Usuario} cuadra con el esquema de V1 (ADR-005). */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class UsuarioTest {

	@Autowired
	EntityManager em;

	@Test
	void guardaYRecuperaUnUsuarioConSusRoles() {
		Usuario nuevo = new Usuario("almacen01", "Almacén 01", "hash-de-prueba", Set.of(Rol.ALMACEN, Rol.SOPORTE));
		em.persist(nuevo);
		em.flush();
		em.clear();

		Usuario leido = em.find(Usuario.class, nuevo.getId());

		assertThat(leido.getNombreUsuario()).isEqualTo("almacen01");
		assertThat(leido.isActivo()).isTrue();
		assertThat(leido.getRoles()).containsExactlyInAnyOrder(Rol.ALMACEN, Rol.SOPORTE);
	}

	@Test
	void elCodigoLoGeneraLaBaseDeDatosYQuedaEnLaEntidad() {
		Usuario nuevo = new Usuario("almacen02", "Almacén 02", "hash-de-prueba", Set.of(Rol.ALMACEN));
		em.persist(nuevo);
		em.flush();

		assertThat(nuevo.getCodigo()).matches("USR-\\d{3,}");
	}

}
