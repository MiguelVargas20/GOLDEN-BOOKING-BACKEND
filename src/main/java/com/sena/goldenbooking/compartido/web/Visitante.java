package com.sena.goldenbooking.compartido.web;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Desde dónde y con qué se entró, en palabras: "Cerca de Bogotá, Colombia" y "Chrome en Windows".
 * Cualquiera de los dos es null si no se sabe. Solo sirve para informar: quien llame
 * directo al backend puede inventar estos datos.
 */
public record Visitante(String lugar, String dispositivo) {

    // Vercel los calcula con la IP (la ubicación es aproximada), pero no reenvía sus cabeceras
    // a otro servidor: vercel.json, en el repo de la web, los agrega a la dirección del login
    private static final String PARAMETRO_CIUDAD = "ciudad";
    private static final String PARAMETRO_PAIS = "pais";
    private static final Pattern CIUDAD = Pattern.compile("[\\p{L}][\\p{L}\\p{M} .'’-]{0,59}");
    private static final Pattern PAIS = Pattern.compile("[A-Z]{2}");

    // El orden importa: Edge y Opera también dicen "Chrome", y Chrome también dice "Safari"
    private static final String[][] NAVEGADORES = {
            {"Edg", "Edge"}, {"OPR/", "Opera"}, {"SamsungBrowser", "Samsung Internet"}, {"Firefox/", "Firefox"},
            {"FxiOS", "Firefox"}, {"Chrome/", "Chrome"}, {"CriOS", "Chrome"}, {"Safari/", "Safari"}};
    // iPhone y iPad dicen "Mac OS X"; Android y ChromeOS dicen "Linux"
    private static final String[][] SISTEMAS = {
            {"iPhone", "iPhone"}, {"iPad", "iPad"}, {"Android", "Android"}, {"Windows", "Windows"},
            {"Mac OS X", "Mac"}, {"CrOS", "Chromebook"}, {"Linux", "Linux"}};

    public static Visitante de(HttpServletRequest peticion) {
        return new Visitante(
                lugar(peticion.getParameter(PARAMETRO_CIUDAD), peticion.getParameter(PARAMETRO_PAIS)),
                dispositivo(peticion.getHeader("User-Agent")));
    }

    private static String lugar(String ciudad, String codigoPais) {
        String pais = codigoPais != null && PAIS.matcher(codigoPais).matches()
                ? Locale.of("", codigoPais).getDisplayCountry(Locale.of("es", "CO")) : null;
        String nombre = decodificar(ciudad);
        if (nombre == null) return pais;
        return "Cerca de " + (pais == null ? nombre : nombre + ", " + pais);
    }

    /** Vercel escribe "Bogot%C3%A1" por Bogotá, y puede llegar todavía así. */
    private static String decodificar(String ciudad) {
        if (ciudad == null) return null;
        try {
            String nombre = URLDecoder.decode(ciudad, StandardCharsets.UTF_8).trim();
            return CIUDAD.matcher(nombre).matches() ? nombre : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String dispositivo(String agente) {
        if (agente == null) return null;
        String navegador = buscar(agente, NAVEGADORES);
        String sistema = buscar(agente, SISTEMAS);
        if (navegador == null) return sistema;
        return sistema == null ? navegador : navegador + " en " + sistema;
    }

    private static String buscar(String agente, String[][] opciones) {
        for (String[] opcion : opciones) {
            if (agente.contains(opcion[0])) return opcion[1];
        }
        return null;
    }
}
