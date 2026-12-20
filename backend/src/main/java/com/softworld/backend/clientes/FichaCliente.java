package com.softworld.backend.clientes;

/**
 * Respuesta de {@code GET /clientes/{id}} (contrato §5 y §7.3).
 *
 * @param id código público del cliente ({@code CLI-0007}), no el id interno
 */
record FichaCliente(String id, String nombre, Contacto contacto, EstadoCliente estado) {

    /**
     * Los dos datos son opcionales y pueden ser nulos.
     */
    record Contacto(String telefono, String email) {

        /**
         * Sin esto, escribir la ficha en un log dejaría los datos de contacto a la vista (R4-06).
         */
        @Override
        public String toString() {
            return "Contacto[oculto]";
        }

    }

}
