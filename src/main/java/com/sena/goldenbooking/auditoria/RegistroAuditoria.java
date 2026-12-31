package com.sena.goldenbooking.auditoria;

import java.util.Date;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Quién hizo una acción delicada, sobre qué y cuándo. No tiene pantalla: se consulta en
 * MongoDB, colección "auditoria". Nunca guarda contraseñas, tokens ni documentos.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "auditoria")
public class RegistroAuditoria {

    @Id
    private String id;

    private AccionAuditada accion;

    /** Nombre de usuario de quien hizo la acción. */
    private String autor;

    /** Sobre qué: un nombre de usuario o la ruta de lo que se borró. */
    private String objetivo;

    private String detalle;

    private String ip;

    /** MongoDB borra el registro solo a los 180 días. */
    @Indexed(expireAfter = "180d")
    private Date fecha;
}
