package com.sena.goldenbooking.usuarios.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

import com.sena.goldenbooking.compartido.exception.SolicitudInvalidaException;

/**
 * Qué contraseñas se aceptan al registrarse, cambiarla o restablecerla. Además del largo,
 * rechaza las que se prueban primero al adivinar: "Colombia123" cumple con la mayúscula y
 * el número, pero cae en los primeros intentos. Las ya guardadas siguen sirviendo.
 */
public final class ReglasPassword {

    public static final int LONGITUD_MINIMA = 8;

    /** Con una palabra común, hasta este número de cifras o símbolos alrededor sigue siendo fácil. */
    private static final int MAXIMO_ADORNO = 5;

    private static final String[] SECUENCIAS = {
            "01234567890123456789", "98765432109876543210",
            "abcdefghijklmnopqrstuvwxyz", "zyxwvutsrqponmlkjihgfedcba",
            "qwertyuiopasdfghjklzxcvbnm", "1q2w3e4r5t6y7u8i9o0p", "qazwsxedcrfvtgbyhnujmikolp"
    };

    /** En minúsculas, sin tildes y con la ñ como n. */
    private static final Set<String> PALABRAS_COMUNES = Set.of(
            // De siempre
            "password", "passw", "pass", "contrasena", "clave", "miclave", "claves", "secreto", "secret", "acceso",
            "admin", "administrador", "administrator", "root", "usuario", "user", "cliente", "recepcion", "invitado",
            "test", "testing", "prueba", "pruebas", "demo", "temporal", "cambiar", "cambiame", "welcome", "bienvenido",
            "bienvenida", "letmein", "login", "master", "hola", "holamundo", "hello", "qwerty", "qwertyuiop", "asdf",
            "asdfgh", "asdfghjkl", "zxcvbnm", "abc", "abcd", "abcdef", "qwe", "asd", "iloveyou", "monkey", "dragon",
            "sunshine", "princess", "shadow", "football", "baseball", "superman", "batman", "pokemon", "starwars",
            // De por aquí
            "colombia", "bogota", "medellin", "cali", "barranquilla", "cartagena", "bucaramanga", "sena", "teamo",
            "tequiero", "amor", "miamor", "amorcito", "princesa", "estrella", "mariposa", "familia", "mifamilia",
            "futbol", "nacional", "millonarios", "santafe", "america", "junior", "diosesamor", "jesus", "cristo",
            "corazon", "chocolate", "verano", "invierno", "enero", "diciembre",
            // De este sitio
            "golden", "booking", "goldenbooking", "valledorado", "clubvalledorado", "club", "hotel", "reserva", "reservas");

    private ReglasPassword() { }

    /** Lanza SolicitudInvalidaException, con el motivo para mostrar, si la contraseña no sirve. */
    public static void validar(String password, String usuario, String correo) {
        if (password == null || password.length() < LONGITUD_MINIMA) {
            throw new SolicitudInvalidaException("La contraseña debe tener mínimo " + LONGITUD_MINIMA + " caracteres.");
        }
        if (esFacilDeAdivinar(password, usuario, correo)) {
            throw new SolicitudInvalidaException(
                    "Esa contraseña es muy fácil de adivinar. Usa otra, por ejemplo tres palabras que no tengan relación.");
        }
    }

    private static boolean esFacilDeAdivinar(String password, String usuario, String correo) {
        String texto = simplificar(password);
        String cuenta = correo == null ? null : correo.split("@", 2)[0];
        if (texto.chars().distinct().count() <= 2) return true; // 11111111, abababab
        if (esIgual(texto, usuario) || esIgual(texto, cuenta) || esIgual(texto, correo)) return true;
        for (String secuencia : SECUENCIAS) {
            if (secuencia.contains(texto)) return true;
        }

        String palabra = sinAdorno(password);
        if (palabra.isEmpty() || texto.length() - palabra.length() > MAXIMO_ADORNO) return false;
        String sinDisfraz = palabra.replace('0', 'o').replace('1', 'i').replace('3', 'e').replace('4', 'a')
                .replace('5', 's').replace('@', 'a').replace('$', 's'); // p4ssw0rd -> password
        return PALABRAS_COMUNES.contains(sinDisfraz)
                || esIgual(palabra, sinAdorno(usuario)) || esIgual(palabra, sinAdorno(cuenta));
    }

    private static boolean esIgual(String texto, String dato) {
        return dato != null && texto.equals(simplificar(dato));
    }

    /** Quita lo que se agrega para "cumplir": Colombia123! -> colombia */
    private static String sinAdorno(String texto) {
        return texto == null ? null : simplificar(texto).replaceAll("^[^a-z]+|[^a-z]+$", "");
    }

    private static String simplificar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
