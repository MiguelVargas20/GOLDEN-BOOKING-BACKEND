package com.sena.goldenbooking.compartido.web;

import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;

/** La IP de quien usa la web. */
public final class IpVisitante {

    // Vercel anota aquí la IP del visitante al reenviar /auth. Quien llame directo al
    // backend puede inventarla: sirve para contar y para informar, no para dar permisos.
    private static final String CABECERA_VERCEL = "X-Vercel-Forwarded-For";
    private static final Pattern FORMATO = Pattern.compile("[0-9a-fA-F:.]{3,45}");

    private IpVisitante() { }

    public static String de(HttpServletRequest peticion) {
        String cabecera = peticion.getHeader(CABECERA_VERCEL);
        String ip = cabecera == null ? "" : cabecera.split(",", 2)[0].trim();
        return FORMATO.matcher(ip).matches() ? ip : peticion.getRemoteAddr();
    }
}
