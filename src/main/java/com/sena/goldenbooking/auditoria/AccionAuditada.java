package com.sena.goldenbooking.auditoria;

/** Acciones delicadas que quedan en el registro. */
public enum AccionAuditada {
    /** Entró un administrador o recepción. */
    INGRESO_PERSONAL,
    PASSWORD_CAMBIADA,
    CORREO_CAMBIADO,
    /** Cuenta creada desde el panel (el registro público no se anota). */
    CUENTA_CREADA,
    ROLES_CAMBIADOS,
    CUENTA_DESACTIVADA,
    CUENTA_ACTIVADA,
    CUENTA_ELIMINADA,
    /** Se borró algo distinto de una cuenta: habitación, espacio, evento, consumo, imagen... */
    ELIMINACION
}
