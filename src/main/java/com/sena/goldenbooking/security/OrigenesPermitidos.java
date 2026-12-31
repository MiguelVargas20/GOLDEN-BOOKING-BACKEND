package com.sena.goldenbooking.security;

import java.util.Arrays;
import java.util.List;

import lombok.extern.slf4j.Slf4j;

/**
 * Lee la lista de orígenes permitidos (app.cors.allowed-origins / CORS_ALLOWED_ORIGINS),
 * la misma para CORS y para el WebSocket.
 *
 * Solo direcciones exactas: las que traen un comodín se ignoran (con un aviso en el log).
 * Con {@code https://golden-booking-frontend-*.vercel.app} bastaba crear en Vercel un
 * proyecto con un nombre parecido para pedir /auth/refresh con la cookie de otra persona
 * y leer su token. Para probar una vista previa, agrega su dirección completa.
 *
 * Quita la "/" final porque el navegador envía el origen sin ella y si no, nunca coincidiría.
 */
@Slf4j
public final class OrigenesPermitidos {

    private OrigenesPermitidos() {
    }

    public static List<String> parsear(String valor) {
        if (valor == null) return List.of();
        return Arrays.stream(valor.split(","))
                .map(String::trim)
                .map(origen -> origen.replaceAll("/+$", ""))
                .filter(origen -> !origen.isEmpty())
                .filter(OrigenesPermitidos::esExacto)
                .toList();
    }

    private static boolean esExacto(String origen) {
        if (!origen.contains("*")) return true;
        log.warn("Origen ignorado en CORS_ALLOWED_ORIGINS: '{}'. No se admiten comodines; usa la dirección exacta.", origen);
        return false;
    }
}
