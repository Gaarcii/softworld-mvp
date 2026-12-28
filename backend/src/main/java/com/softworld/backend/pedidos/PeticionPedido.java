package com.softworld.backend.pedidos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.UUID;

import java.time.Instant;
import java.util.List;

/**
 * Cuerpo de {@code POST /pedidos} (contrato §7.5). Las anotaciones cubren las reglas 1 a 3, salvo la de no repetir
 * producto.
 *
 * @param idOrigen             es texto y no {@code java.util.UUID} para que, si no es válido, el error indique el campo
 * @param fechaCreacionCliente opcional e informativa
 */
record PeticionPedido(
        @NotNull(message = "Falta el identificador de origen del pedido")
        @UUID(letterCase = UUID.LetterCase.INSENSITIVE, allowNil = false,
                message = "El identificador de origen no es un UUID válido") String idOrigen,
        @NotBlank(message = "Elige un cliente") String clienteId,
        Instant fechaCreacionCliente,
        @NotNull(message = "Añade al menos un producto")
        @Size(min = 1, max = 50, message = "Un pedido tiene entre 1 y 50 líneas")
        List<@NotNull(message = "La línea está vacía") @Valid Linea> lineas) {

    List<String> codigosDeProducto() {
        return lineas.stream().map(Linea::productoId).toList();
    }

    record Linea(
            @NotBlank(message = "Elige un producto") String productoId,
            @NotNull(message = "Indica la cantidad")
            @Min(value = 1, message = "La cantidad mínima es 1")
            @Max(value = 9999, message = "La cantidad máxima es 9999") Integer cantidad) {
    }

}
