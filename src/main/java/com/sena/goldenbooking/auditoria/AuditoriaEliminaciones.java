package com.sena.goldenbooking.auditoria;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Anota todo DELETE que sí borró algo. Está aquí y no en cada servicio para que un
 * endpoint nuevo quede registrado sin tener que acordarse.
 */
@Component
public class AuditoriaEliminaciones implements HandlerInterceptor, WebMvcConfigurer {

    private final AuditoriaService auditoria;

    public AuditoriaEliminaciones(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        // Las cuentas las anota UsuarioServiceImpl, que todavía sabe el nombre de usuario
        registro.addInterceptor(this).addPathPatterns("/api/**").excludePathPatterns("/api/usuarios/**");
    }

    @Override
    public void afterCompletion(HttpServletRequest peticion, HttpServletResponse respuesta, Object manejador, Exception error) {
        if (error == null && "DELETE".equals(peticion.getMethod()) && respuesta.getStatus() < 300) {
            auditoria.registrar(AccionAuditada.ELIMINACION, peticion.getRequestURI(), null);
        }
    }
}
