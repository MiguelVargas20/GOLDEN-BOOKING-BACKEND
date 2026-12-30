package com.sena.goldenbooking.usuarios.model;

public enum Rol {
    ROL_ADMIN,
    /** Atiende el día a día (reservas, consumos, mensajes) sin configuración, usuarios ni finanzas. */
    ROL_RECEPCION,
    ROL_CLIENTE;

    /** ¿Trabaja en el club? (administrador o recepción) */
    public boolean esPersonal() {
        return this != ROL_CLIENTE;
    }
}
 