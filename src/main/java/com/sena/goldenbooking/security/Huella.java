package com.sena.goldenbooking.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Huella SHA-256 de un token. En la base se guarda la huella y nunca el token:
 * quien lograra leer la base no podría usar ninguno, porque no se puede volver atrás.
 */
public final class Huella {

    private Huella() { }

    public static String de(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e); // toda JVM lo trae
        }
    }
}
