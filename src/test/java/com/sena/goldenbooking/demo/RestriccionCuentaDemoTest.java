package com.sena.goldenbooking.demo;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.sena.goldenbooking.compartido.exception.AccesoDenegadoException;

class RestriccionCuentaDemoTest {

    private final CuentaDemoService cuentaDemo = mock(CuentaDemoService.class);
    private final RestriccionCuentaDemo restriccion = new RestriccionCuentaDemo(cuentaDemo);

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private boolean pedir(String usuario, String metodo, String ruta) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(usuario, null, List.of()));
        return restriccion.preHandle(new MockHttpServletRequest(metodo, ruta), new MockHttpServletResponse(), new Object());
    }

    @ParameterizedTest
    @CsvSource({
        "GET,/api/habitaciones",
        "GET,/api/usuarios/perfil/d1",
        "PATCH,/api/reservas/deporte/r1/cancelar",
        "PATCH,/api/reservas/hotel/r1/reprogramar",
        "PATCH,/api/notificaciones/leidas"
    })
    void laDemoPuedeVerYGestionarSusReservas(String metodo, String ruta) {
        assertTrue(pedir(CuentaDemoService.USUARIO, metodo, ruta));
    }

    @Test
    void laDemoReservaDentroDeSuCupo() {
        assertTrue(pedir(CuentaDemoService.USUARIO, "POST", "/api/reservas/hotel"));
        verify(cuentaDemo).validarCupoDeReservas();
    }

    @ParameterizedTest
    @CsvSource({
        "PATCH,/api/usuarios/perfil/d1",
        "POST,/api/contacto",
        "POST,/api/calificaciones",
        "PUT,/api/reservas/deporte/r1",
        "DELETE,/api/reservas/deporte/r1",
        "POST,/api/algo-nuevo"
    })
    void laDemoNoPuedeCambiarLoDemas(String metodo, String ruta) {
        assertThrows(AccesoDenegadoException.class, () -> pedir(CuentaDemoService.USUARIO, metodo, ruta));
    }

    @Test
    void losDemasUsuariosNoTienenRestriccion() {
        assertTrue(pedir("ana", "PATCH", "/api/usuarios/perfil/u1"));
        assertTrue(pedir("ana", "POST", "/api/contacto"));
    }
}
