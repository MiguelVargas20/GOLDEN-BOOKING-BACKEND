package com.sena.goldenbooking.auditoria;

import java.util.Date;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.sena.goldenbooking.compartido.web.IpVisitante;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class AuditoriaService {

    private final AuditoriaRepository repo;

    public AuditoriaService(AuditoriaRepository repo) {
        this.repo = repo;
    }

    /** Anota una acción de quien tiene la sesión. */
    public void registrar(AccionAuditada accion, String objetivo, String detalle) {
        Authentication sesion = SecurityContextHolder.getContext().getAuthentication();
        registrar(sesion != null ? sesion.getName() : null, accion, objetivo, detalle);
    }

    /**
     * Anota una acción de 'autor' (al entrar o cambiar la contraseña aún no hay sesión).
     * Nunca lanza error: si el registro falla, la acción ya hecha no se debe caer.
     */
    public void registrar(String autor, AccionAuditada accion, String objetivo, String detalle) {
        try {
            repo.save(RegistroAuditoria.builder()
                    .accion(accion).autor(autor).objetivo(objetivo).detalle(detalle)
                    .ip(ip()).fecha(new Date()).build());
        } catch (RuntimeException e) {
            log.error("No se pudo guardar en el registro: {} de '{}' sobre '{}'. {}", accion, autor, objetivo, e.getMessage());
        }
    }

    private static String ip() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes peticion
                ? IpVisitante.de(peticion.getRequest()) : null;
    }
}
