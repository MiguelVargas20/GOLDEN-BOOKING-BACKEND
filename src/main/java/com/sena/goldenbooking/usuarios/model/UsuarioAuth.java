package com.sena.goldenbooking.usuarios.model;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Data;
import lombok.NoArgsConstructor;

@Document(collection = "UsuarioAuth")
@NoArgsConstructor
@Data

public class UsuarioAuth {  
    @Id
    private String id;
    
    @Indexed(unique = true)
    private String user;

    private String pwd;

    private List<Rol> rls;

    /** Los tokens emitidos antes de esta fecha ya no sirven. null: nunca se han cerrado sus sesiones. */
    private Date sesionesDesde;

    public UsuarioAuth(String id, String user, String pwd, List<Rol> rls) {
        this.id = id;
        this.user = user;
        this.pwd = pwd;
        this.rls = rls;
    }

    /**
     * Cambia la contraseña (ya cifrada) e invalida los tokens emitidos hasta ahora.
     * Se guarda sin milisegundos porque la fecha de emisión del JWT tampoco los tiene:
     * si no, se rechazaría el token de quien entra en el mismo segundo del cambio.
     */
    public void cambiarPassword(String hash) {
        this.pwd = hash;
        this.sesionesDesde = Date.from(Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }
}
