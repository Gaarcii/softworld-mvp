package com.softworld.backend.clientes;

import com.softworld.backend.compartido.error.CodigoError;
import com.softworld.backend.compartido.error.ErrorDeNegocio;
import com.softworld.backend.compartido.web.Pagina;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Búsqueda y ficha de cliente (REQ-01, contrato §7.3).
 */
@Service
public class ServicioClientes {

    private static final int MINIMO_CARACTERES = 2;

    /**
     * El código desempata: sin él, dos clientes con el mismo nombre podrían repetirse o faltar entre páginas.
     */
    private static final Sort ORDEN = Sort.by("nombre", "codigo");

    private final ClienteRepositorio clientes;

    ServicioClientes(ClienteRepositorio clientes) {
        this.clientes = clientes;
    }

    /**
     * Busca clientes activos por parte del nombre o por código exacto.
     */
    Pagina<ResumenCliente> buscar(String q, int pagina, int tamano) {
        String texto = q.strip();

        if (texto.length() < MINIMO_CARACTERES) {
            throw new ErrorDeNegocio(CodigoError.PARAMETRO_NO_VALIDO, "Escribe al menos 2 caracteres para buscar.");
        }

        Pageable paginacion = PageRequest.of(pagina, tamano, ORDEN);
        Page<Cliente> encontrados = clientes.findByEstadoAndNombreContainingIgnoreCaseOrEstadoAndCodigo(
                EstadoCliente.ACTIVO, texto, EstadoCliente.ACTIVO, texto, paginacion);

        return Pagina.de(encontrados, ServicioClientes::aResumen);
    }

    /**
     * Devuelve la ficha en cualquier estado: un cliente inactivo también se puede consultar.
     *
     * @param codigo código público del cliente ({@code CLI-0007})
     */
    FichaCliente ver(String codigo) {
        return clientes.findByCodigo(codigo)
                .map(ServicioClientes::aFicha)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.CLIENTE_NO_ENCONTRADO,
                        "No encontramos ese cliente. Comprueba el código o búscalo por su nombre."));
    }

    /**
     * Para el módulo {@code pedidos}. Devuelve también los inactivos y no lanza ningún error: quien llama decide cuál toca.
     *
     * @param codigo código público del cliente ({@code CLI-0007})
     */
    public Optional<ClienteParaPedido> buscarParaPedido(String codigo) {
        return clientes.findByCodigo(codigo).map(ServicioClientes::aClienteParaPedido);
    }

    /**
     * Para el módulo {@code pedidos}, que guarda ids internos y tiene que mostrar códigos y nombres. Incluye los
     * inactivos, y el orden no tiene por qué ser el de {@code ids}.
     */
    public List<ClienteParaPedido> buscarPorIds(Collection<Long> ids) {
        return clientes.findAllById(ids).stream().map(ServicioClientes::aClienteParaPedido).toList();
    }

    private static ClienteParaPedido aClienteParaPedido(Cliente cliente) {
        return new ClienteParaPedido(cliente.getId(), cliente.getCodigo(), cliente.getNombre(),
                cliente.getEstado() == EstadoCliente.ACTIVO);
    }

    private static ResumenCliente aResumen(Cliente cliente) {
        return new ResumenCliente(cliente.getCodigo(), cliente.getNombre(), cliente.getEstado());
    }

    private static FichaCliente aFicha(Cliente cliente) {
        FichaCliente.Contacto contacto = new FichaCliente.Contacto(cliente.getTelefono(), cliente.getEmail());
        return new FichaCliente(cliente.getCodigo(), cliente.getNombre(), contacto, cliente.getEstado());
    }

}
