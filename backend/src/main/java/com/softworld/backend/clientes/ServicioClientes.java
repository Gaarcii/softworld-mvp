package com.softworld.backend.clientes;

import com.softworld.backend.compartido.error.CodigoError;
import com.softworld.backend.compartido.error.ErrorDeNegocio;
import com.softworld.backend.compartido.web.Pagina;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
class ServicioClientes {

    private final ClienteRepositorio clientes;

    ServicioClientes(ClienteRepositorio clientes) {
        this.clientes = clientes;
    }

    FichaCliente ver(String codigo) {
        return clientes.findByCodigo(codigo).map(cliente -> new FichaCliente(cliente.getCodigo(), cliente.getNombre(), new FichaCliente.Contacto(cliente.getTelefono(), cliente.getEmail()), cliente.getEstado())).orElseThrow(() -> new ErrorDeNegocio(CodigoError.CLIENTE_NO_ENCONTRADO, "No encontramos ese cliente. Comprueba el código o búscalo por su nombre."));
    }

    Pagina<ResumenCliente> buscar(String q, int pagina, int tamano) {
        String texto = q.strip();

        if (texto.length() < 2) {
            throw new ErrorDeNegocio(CodigoError.PARAMETRO_NO_VALIDO, "Escribe al menos 2 caracteres para buscar.");
        }

        Pageable orden = PageRequest.of(pagina, tamano, Sort.by("nombre", "codigo"));

        Page<Cliente> encontrados = clientes.findByEstadoAndNombreContainingIgnoreCaseOrEstadoAndCodigo(EstadoCliente.ACTIVO, texto, EstadoCliente.ACTIVO, texto, orden);

        return Pagina.de(encontrados, cliente -> new ResumenCliente(cliente.getCodigo(), cliente.getNombre(), cliente.getEstado()));
    }

}