package com.sena.goldenbooking.auth.service;

import org.springframework.stereotype.Service;

import com.sena.goldenbooking.auditoria.AccionAuditada;
import com.sena.goldenbooking.auditoria.AuditoriaService;
import com.sena.goldenbooking.compartido.email.EmailService;
import com.sena.goldenbooking.compartido.web.Visitante;
import com.sena.goldenbooking.usuarios.model.Rol;
import com.sena.goldenbooking.usuarios.model.Usuario;
import com.sena.goldenbooking.usuarios.model.UsuarioAuth;

/** Deja constancia de lo que pasa con una cuenta y le avisa por correo a su dueño. */
@Service
public class AvisosSeguridadService {

    private final AuditoriaService auditoria;
    private final EmailService email;

    public AvisosSeguridadService(AuditoriaService auditoria, EmailService email) {
        this.auditoria = auditoria;
        this.email = email;
    }

    /** Al entrar con contraseña (renovar la sesión no cuenta). Los clientes no se anotan. */
    public void ingreso(UsuarioAuth auth, Usuario perfil, Visitante visitante) {
        if (auth.getRls().stream().noneMatch(Rol::esPersonal)) return;
        auditoria.registrar(auth.getUser(), AccionAuditada.INGRESO_PERSONAL, auth.getUser(), null);
        if (auth.getRls().contains(Rol.ROL_ADMIN)) {
            email.enviarAvisoIngresoAdmin(perfil.getCorreo(), auth.getUser(), visitante);
        }
    }

    public void passwordCambiada(UsuarioAuth auth, Usuario perfil, String como) {
        auditoria.registrar(auth.getUser(), AccionAuditada.PASSWORD_CAMBIADA, auth.getUser(), como);
        email.enviarAvisoPasswordCambiada(perfil.getCorreo(), auth.getUser());
    }

    /** Se avisa al correo anterior: si no fue el dueño, es el único que él todavía controla. */
    public void correoCambiado(String usuario, String anterior, String nuevo) {
        auditoria.registrar(AccionAuditada.CORREO_CAMBIADO, usuario, anterior + " -> " + nuevo);
        if (anterior != null && !anterior.isBlank()) {
            email.enviarAvisoCorreoCambiado(anterior, usuario, nuevo);
        }
    }
}
