package com.softworld.backend.acceso;

import java.util.EnumSet;
import java.util.Set;

import org.hibernate.annotations.Generated;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/** Cuenta nominativa (REQ-06). La API la identifica por {@code codigo}; el {@code id} no sale del backend (ADR-005). */
@Entity
@Table(name = "usuario")
class Usuario {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** {@code USR-003}. Lo calcula PostgreSQL al insertar. */
	@Generated
	@Column(name = "codigo", insertable = false, updatable = false)
	private String codigo;

	/** Lo que se escribe en el login, siempre en minúsculas. */
	@Column(name = "nombre_usuario", nullable = false, length = 50)
	private String nombreUsuario;

	@Column(name = "nombre", nullable = false, length = 100)
	private String nombre;

	/** Hash BCrypt (ADR-006). */
	@Column(name = "contrasena_hash", nullable = false, length = 100)
	private String contrasenaHash;

	/** Vigencia de la cuenta (S-40). */
	@Column(name = "activo", nullable = false)
	private boolean activo = true;

	/** Se cargan siempre con el usuario: son cinco como mucho y sin ellos no se puede hacer nada. */
	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "usuario_rol", joinColumns = @JoinColumn(name = "usuario_id"))
	@Column(name = "rol", nullable = false, length = 20)
	@Enumerated(EnumType.STRING)
	private Set<Rol> roles = EnumSet.noneOf(Rol.class);

	/** Solo para JPA. */
	protected Usuario() {
	}

	Usuario(String nombreUsuario, String nombre, String contrasenaHash, Set<Rol> roles) {
		this.nombreUsuario = nombreUsuario;
		this.nombre = nombre;
		this.contrasenaHash = contrasenaHash;
		this.roles.addAll(roles);
	}

	Long getId() {
		return id;
	}

	String getCodigo() {
		return codigo;
	}

	String getNombreUsuario() {
		return nombreUsuario;
	}

	String getNombre() {
		return nombre;
	}

	String getContrasenaHash() {
		return contrasenaHash;
	}

	boolean isActivo() {
		return activo;
	}

	Set<Rol> getRoles() {
		return roles;
	}

}
