package com.sena.goldenbooking.demo;

import java.util.Set;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.sena.goldenbooking.compartido.exception.AccesoDenegadoException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Lo que puede hacer la cuenta de demostración: ver todo lo de un cliente,
 * reservar y gestionar sus reservas y notificaciones. Lo demás (perfil,
 * mensajes, opiniones...) se rechaza, porque la cuenta la comparten todos.
 *
 * Es una lista de lo PERMITIDO: un endpoint nuevo queda bloqueado para la demo
 * hasta que se agregue aquí.
 */
@Component
public class RestriccionCuentaDemo implements HandlerInterceptor, WebMvcConfigurer {

    private static final Set<String> SOLO_LECTURA = Set.of("GET", "HEAD", "OPTIONS");
    private static final Set<String> CREAR_RESERVA = Set.of("/api/reservas/deporte", "/api/reservas/hotel");

    private final CuentaDemoService cuentaDemo;

    public RestriccionCuentaDemo(CuentaDemoService cuentaDemo) {
        this.cuentaDemo = cuentaDemo;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(this).addPathPatterns("/api/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest peticion, HttpServletResponse respuesta, Object manejador) {
        String metodo = peticion.getMethod();
        if (SOLO_LECTURA.contains(metodo)
                || !CuentaDemoService.esDemo(SecurityContextHolder.getContext().getAuthentication())) {
            return true;
        }

        String ruta = peticion.getRequestURI();
        if (metodo.equals("POST") && CREAR_RESERVA.contains(ruta)) {
            cuentaDemo.validarCupoDeReservas();
            return true;
        }
        if (metodo.equals("PATCH") && (ruta.startsWith("/api/reservas/") || ruta.startsWith("/api/notificaciones/"))) {
            return true;
        }
        throw new AccesoDenegadoException(
                "Estás en la cuenta de demostración, que no permite este cambio. Crea tu cuenta gratis para probarlo.");
    }
}
