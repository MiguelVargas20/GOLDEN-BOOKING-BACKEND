package com.sena.goldenbooking.auth.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.sena.goldenbooking.auth.model.IntentoFallido;
import com.sena.goldenbooking.auth.repository.IntentoFallidoRepository;
import com.sena.goldenbooking.compartido.exception.DemasiadosIntentosException;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

/**
 * Rate limiting simple basado en un contador con TTL en Mongo (mismo patrón
 * que TokenInvalidado). Se usa en AuthController para login y para
 * solicitar-recuperación, donde antes no había ningún límite de intentos.
 *
 * No es un lock atómico a nivel de Mongo (es lectura + escritura, como el
 * resto del proyecto) — para el volumen de tráfico de este backend es
 * suficiente. Si el día de mañana esto corre con mucho tráfico concurrente
 * real, la mejora natural es usar findAndModify con $inc para que el
 * incremento sea atómico.
 */
@Slf4j
@Service
public class RateLimitService {

    // Vercel anota aquí la IP del visitante al reenviar /auth. Quien llame directo al
    // backend puede inventarla: por eso también hay un tope por conexión (FACTOR_CONEXION).
    private static final String CABECERA_IP_VERCEL = "X-Vercel-Forwarded-For";
    private static final Pattern FORMATO_IP = Pattern.compile("[0-9a-fA-F:.]{3,45}");
    private static final int FACTOR_CONEXION = 10;

    private final IntentoFallidoRepository repo;

    public RateLimitService(IntentoFallidoRepository repo) {
        this.repo = repo;
    }

    /**
     * Lanza DemasiadosIntentosException si 'clave' ya alcanzó 'maxIntentos'
     * dentro de su ventana vigente. Se llama ANTES de intentar la operación
     * protegida (login, envío de correo de recuperación, etc.).
     */
    public void verificarNoBloqueado(String clave, int maxIntentos) {
        repo.findById(clave)
                .filter(i -> i.getExpiracion().after(new Date())) // ignora entradas ya vencidas
                .ifPresent(i -> {
                    if (i.getContador() >= maxIntentos) {
                        log.warn("Bloqueado por rate limit: {} ({} intentos)", clave, i.getContador());
                        throw new DemasiadosIntentosException(
                                "Demasiados intentos. Intenta de nuevo en unos minutos.");
                    }
                });
    }

    /**
     * Suma un intento a 'clave'. Si no existe o su ventana ya venció, arranca
     * un contador nuevo con 'ventanaMinutos' de vigencia.
     */
    public void registrarIntento(String clave, int ventanaMinutos) {
        IntentoFallido intento = repo.findById(clave).orElse(null);
        Date ahora = new Date();

        if (intento == null || intento.getExpiracion().before(ahora)) {
            intento = IntentoFallido.builder()
                    .clave(clave)
                    .contador(1)
                    .expiracion(Date.from(LocalDateTime.now().plusMinutes(ventanaMinutos)
                            .atZone(ZoneId.systemDefault()).toInstant()))
                    .build();
        } else {
            intento.setContador(intento.getContador() + 1);
        }

        repo.save(intento);
    }

    /** Se llama tras una operación exitosa (ej. login correcto) para resetear el contador. */
    public void limpiar(String clave) {
        repo.deleteById(clave);
    }

    /**
     * Igual que verificarNoBloqueado, pero por la IP de quien llama. El login llega a través
     * de Vercel, así que muchos visitantes comparten la IP de la conexión: cada uno tiene su
     * propio contador, y la conexión uno común diez veces mayor.
     */
    public void verificarIp(String accion, HttpServletRequest request, int maxIntentos) {
        String visitante = ipVisitante(request);
        verificarNoBloqueado(accion + ":" + visitante, maxIntentos);
        if (!visitante.equals(request.getRemoteAddr())) {
            verificarNoBloqueado(claveConexion(accion, request), maxIntentos * FACTOR_CONEXION);
        }
    }

    /** Suma un intento a los contadores que revisa verificarIp. */
    public void registrarIntentoIp(String accion, HttpServletRequest request, int ventanaMinutos) {
        String visitante = ipVisitante(request);
        registrarIntento(accion + ":" + visitante, ventanaMinutos);
        if (!visitante.equals(request.getRemoteAddr())) {
            registrarIntento(claveConexion(accion, request), ventanaMinutos);
        }
    }

    private static String claveConexion(String accion, HttpServletRequest request) {
        return accion + "-conexion:" + request.getRemoteAddr();
    }

    private static String ipVisitante(HttpServletRequest request) {
        String cabecera = request.getHeader(CABECERA_IP_VERCEL);
        String ip = cabecera == null ? "" : cabecera.split(",", 2)[0].trim();
        return FORMATO_IP.matcher(ip).matches() ? ip : request.getRemoteAddr();
    }
}
