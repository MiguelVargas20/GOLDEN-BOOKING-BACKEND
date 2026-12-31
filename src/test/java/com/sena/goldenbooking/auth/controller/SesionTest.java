package com.sena.goldenbooking.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.sena.goldenbooking.auth.dto.LoginDto;
import com.sena.goldenbooking.auth.service.AuthService;
import com.sena.goldenbooking.auth.service.AvisosSeguridadService;
import com.sena.goldenbooking.auth.service.RateLimitService;
import com.sena.goldenbooking.auth.service.RefreshTokenService;
import com.sena.goldenbooking.auth.service.RefreshTokenService.RefreshTokenPair;
import com.sena.goldenbooking.auth.service.TokenService;
import com.sena.goldenbooking.compartido.email.EmailService;
import com.sena.goldenbooking.compartido.exception.AccesoDenegadoException;
import com.sena.goldenbooking.demo.CuentaDemoService;
import com.sena.goldenbooking.security.JwtService;
import com.sena.goldenbooking.usuarios.model.Documento;
import com.sena.goldenbooking.usuarios.model.EstadoUsuario;
import com.sena.goldenbooking.usuarios.model.Rol;
import com.sena.goldenbooking.usuarios.model.Usuario;
import com.sena.goldenbooking.usuarios.model.UsuarioAuth;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;
import com.sena.goldenbooking.usuarios.repository.UsuarioRepository;

/** La cookie de la sesión: cuánto dura y quién puede usarla. */
class SesionTest {

    private final RefreshTokenService refresh = mock(RefreshTokenService.class);
    private final MockHttpServletResponse respuesta = new MockHttpServletResponse();
    private AuthController auth;

    @BeforeEach
    void setUp() {
        UsuarioAuthRepository authRepo = mock(UsuarioAuthRepository.class);
        UsuarioRepository usuarioRepo = mock(UsuarioRepository.class);
        UsuarioAuth credenciales = new UsuarioAuth("u1", "ana", "hash", List.of(Rol.ROL_CLIENTE));
        when(authRepo.findByUser("ana")).thenReturn(Optional.of(credenciales));
        when(authRepo.findById("u1")).thenReturn(Optional.of(credenciales));
        when(usuarioRepo.findById("u1")).thenReturn(Optional.of(Usuario.builder().id("u1").nomUsr("Ana").apellUsr("Paz")
                .docId(new Documento("CC", "123")).estado(EstadoUsuario.ACTIVO).verificado(true).build()));

        JwtService jwt = mock(JwtService.class);
        when(jwt.generarToken(anyString(), any(), anyString(), anyString(), anyString())).thenReturn("acceso");
        when(refresh.crearNuevoRefreshToken(anyString(), anyBoolean())).thenAnswer(i -> par(i.getArgument(1)));
        when(refresh.rotar("cookie")).thenAnswer(i -> par(true));

        auth = new AuthController(jwt, mock(AuthenticationManager.class), authRepo, usuarioRepo,
                mock(PasswordEncoder.class), mock(AuthService.class), mock(TokenService.class), refresh,
                mock(EmailService.class), mock(RateLimitService.class), mock(CuentaDemoService.class),
                mock(AvisosSeguridadService.class));
        ReflectionTestUtils.setField(auth, "cookieSameSite", "Strict");
    }

    private static RefreshTokenPair par(boolean recordar) {
        return new RefreshTokenPair("nuevo", Date.from(Instant.now().plus(Duration.ofDays(7))), "u1", recordar);
    }

    private static MockHttpServletRequest deNuestraWeb() {
        MockHttpServletRequest peticion = new MockHttpServletRequest();
        peticion.addHeader(AuthController.CABECERA_CSRF, "1");
        return peticion;
    }

    @Test
    void sinRecordarmeLaCookieSeBorraAlCerrarElNavegador() {
        auth.login(new LoginDto("ana", "x", false), new MockHttpServletRequest(), respuesta);
        assertThat(respuesta.getHeader("Set-Cookie"))
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/auth").doesNotContain("Max-Age", "Expires");
    }

    @Test
    void conRecordarmeLaCookieDuraVariosDias() {
        auth.login(new LoginDto("ana", "x", true), new MockHttpServletRequest(), respuesta);
        assertThat(respuesta.getHeader("Set-Cookie")).contains("Max-Age=6047");
    }

    @Test
    void alRenovarSeDevuelvenLosDatosDelUsuario() {
        Map<String, Object> datos = auth.refresh("cookie", deNuestraWeb(), respuesta).getBody();
        assertThat(datos).containsEntry("id", "u1").containsEntry("nombreCompleto", "Ana Paz")
                .containsEntry("documento", Map.of("tipo", "CC", "numero", "123"))
                .containsEntry("demo", false).containsEntry("token", "acceso");
    }

    @Test
    void otroSitioNoPuedeUsarLaCookie() {
        MockHttpServletRequest deOtroSitio = new MockHttpServletRequest();
        assertThrows(AccesoDenegadoException.class, () -> auth.refresh("cookie", deOtroSitio, respuesta));
        assertThrows(AccesoDenegadoException.class, () -> auth.logout(null, "cookie", deOtroSitio, respuesta));
        assertThrows(AccesoDenegadoException.class, () -> auth.demo(deOtroSitio, respuesta));
        verify(refresh, never()).rotar(anyString());
        verify(refresh, never()).revocarPorToken(anyString());
    }
}
