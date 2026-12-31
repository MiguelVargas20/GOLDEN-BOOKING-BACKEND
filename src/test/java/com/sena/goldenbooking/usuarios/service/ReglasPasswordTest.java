package com.sena.goldenbooking.usuarios.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.sena.goldenbooking.compartido.exception.SolicitudInvalidaException;

class ReglasPasswordTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "12345678", "87654321", "11111111", "abababab", "qwertyui", "1q2w3e4r", "Abcdefgh",
            "Password1", "P4ssw0rd1", "Contraseña123", "Colombia123", "Bogotá2026!", "Admin123", "GoldenBooking1",
            "Millonarios1", "TeAmo123", "123Futbol",
            "Laurap123", "Laura.Perez1" // su usuario y su correo
    })
    void rechazaLasFacilesDeAdivinar(String password) {
        assertThrows(SolicitudInvalidaException.class,
                () -> ReglasPassword.validar(password, "laurap", "laura.perez@correo.com"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Segura123", "LunaCampoRio7", "colombia tierra querida", "Admin-Verde-Mesa9", "K7#mPq2x", "83920174", "Hola8472910384"
    })
    void aceptaLasDemas(String password) {
        assertDoesNotThrow(() -> ReglasPassword.validar(password, "laurap", "laura.perez@correo.com"));
    }

    @Test
    void rechazaSuUsuarioOSuCorreoAunqueTenganMuchosNumeros() {
        for (String igual : new String[] {"Ana19901231", "ana.paz1990123", "Ana.Paz1990123@correo.com"}) {
            assertThrows(SolicitudInvalidaException.class,
                    () -> ReglasPassword.validar(igual, "ana19901231", "ana.paz1990123@correo.com"));
        }
    }

    @Test
    void exigeOchoCaracteres() {
        assertThrows(SolicitudInvalidaException.class, () -> ReglasPassword.validar("K7#mPq2", "ana", null));
        assertThrows(SolicitudInvalidaException.class, () -> ReglasPassword.validar(null, "ana", null));
    }
}
