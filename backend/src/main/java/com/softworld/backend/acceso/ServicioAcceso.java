package com.softworld.backend.acceso;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import com.softworld.backend.compartido.error.CodigoError;
import com.softworld.backend.compartido.error.DemasiadasPeticiones;
import com.softworld.backend.compartido.error.ErrorDeNegocio;

/** Acceso con cuenta nominativa (REQ-06, contrato §7.2). */
@Service
public class ServicioAcceso {

	private static final Logger log = LoggerFactory.getLogger(ServicioAcceso.class);

	private final UsuarioRepositorio usuarios;
	private final PasswordEncoder passwordEncoder;
	private final EmisorTokens emisorTokens;
	private final LimiteAccesos limite;

	/** Hash de una contraseña al azar, para comparar cuando el usuario no existe. */
	private final String hashDeRelleno;

	ServicioAcceso(UsuarioRepositorio usuarios, PasswordEncoder passwordEncoder, EmisorTokens emisorTokens,
			LimiteAccesos limite) {
		this.usuarios = usuarios;
		this.passwordEncoder = passwordEncoder;
		this.emisorTokens = emisorTokens;
		this.limite = limite;
		this.hashDeRelleno = passwordEncoder.encode(UUID.randomUUID().toString());
	}

	RespuestaLogin entrar(PeticionLogin peticion) {
		// En la base de datos los nombres están en minúsculas (ADR-005).
		String nombreUsuario = peticion.usuario().strip().toLowerCase(Locale.ROOT);
		contarIntento(nombreUsuario);

		Usuario usuario = usuarios.findByNombreUsuario(nombreUsuario).orElse(null);

		// Se compara siempre, también si el usuario no existe: si no, esa respuesta sería más rápida y lo revelaría.
		String hash = usuario == null ? hashDeRelleno : usuario.getContrasenaHash();
		boolean contrasenaCorrecta = passwordEncoder.matches(peticion.contrasena(), hash);

		if (usuario == null || !usuario.isActivo() || !contrasenaCorrecta) {
			// Sin el nombre escrito: es un dato personal y, por error, a veces es la propia contraseña (R4-06).
			log.warn("LOGIN_FALLIDO usuarioId={}", usuario == null ? "desconocido" : usuario.getCodigo());
			throw new ErrorDeNegocio(CodigoError.CREDENCIALES_INCORRECTAS,
					"El usuario o la contraseña no son correctos. Revísalos y vuelve a intentarlo.");
		}

		limite.olvidar(nombreUsuario);
		Jwt token = emisorTokens.emitir(usuario);
		return new RespuestaLogin(token.getTokenValue(), token.getExpiresAt(), aRespuesta(usuario));
	}

	/** @param codigo código del usuario que viene en el token ({@code USR-003}) */
	UsuarioAutenticado buscar(String codigo) {
		return usuarios.findByCodigo(codigo)
				.map(ServicioAcceso::aRespuesta)
				.orElseThrow(() -> new ErrorDeNegocio(CodigoError.NO_AUTENTICADO,
						"Tu sesión ya no es válida. Vuelve a entrar."));
	}

	/**
	 * Id interno del usuario, para guardar quién hace cada operación. No sale por la API (ADR-005).
	 *
	 * @param codigo código del usuario que viene en el token ({@code USR-003})
	 */
	public Long buscarId(String codigo) {
		return usuarios.findByCodigo(codigo)
				.map(Usuario::getId)
				.orElseThrow(() -> new ErrorDeNegocio(CodigoError.NO_AUTENTICADO,
						"Tu sesión ya no es válida. Vuelve a entrar."));
	}

	/** Lo contrario de {@link #buscarId}, para varios usuarios a la vez: el código público de cada id. */
	public Map<Long, String> buscarCodigos(Collection<Long> ids) {
		return usuarios.findAllById(ids).stream().collect(Collectors.toMap(Usuario::getId, Usuario::getCodigo));
	}

	private void contarIntento(String nombreUsuario) {
		try {
			limite.anotarIntento(nombreUsuario);
		} catch (DemasiadasPeticiones e) {
			log.warn("LIMITE_SUPERADO operacion=login");
			throw e;
		}
	}

	private static UsuarioAutenticado aRespuesta(Usuario usuario) {
		return new UsuarioAutenticado(usuario.getCodigo(), usuario.getNombre(), usuario.getRoles());
	}

}
