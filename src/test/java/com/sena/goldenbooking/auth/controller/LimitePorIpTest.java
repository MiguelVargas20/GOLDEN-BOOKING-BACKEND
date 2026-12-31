package com.sena.goldenbooking.auth.controller;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.sena.goldenbooking.auth.dto.LoginDto;
import com.sena.goldenbooking.auth.model.IntentoFallido;
import com.sena.goldenbooking.auth.repository.IntentoFallidoRepository;
import com.sena.goldenbooking.auth.service.AuthService;
import com.sena.goldenbooking.auth.service.AvisosSeguridadService;
import com.sena.goldenbooking.auth.service.RateLimitService;
import com.sena.goldenbooking.auth.service.RefreshTokenService;
import com.sena.goldenbooking.auth.service.TokenService;
import com.sena.goldenbooking.compartido.email.EmailService;
import com.sena.goldenbooking.compartido.exception.DemasiadosIntentosException;
import com.sena.goldenbooking.compartido.exception.SolicitudInvalidaException;
import com.sena.goldenbooking.demo.CuentaDemoService;
import com.sena.goldenbooking.security.JwtService;
import com.sena.goldenbooking.usuarios.controller.UsuarioController;
import com.sena.goldenbooking.usuarios.dto.UsuarioRegistroDto;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;
import com.sena.goldenbooking.usuarios.repository.UsuarioRepository;
import com.sena.goldenbooking.usuarios.service.UsuarioService;

/** Cambiar de usuario o de correo en cada intento no evita el límite: también se cuenta por IP. */
class LimitePorIpTest {

    private final UsuarioService usuarioService = mock(UsuarioService.class);
    private AuthController auth;
    private UsuarioController usuarios;

    @BeforeEach
    void setUp() {
        // Repositorio en memoria: así se prueba el RateLimitService real
        Map<String, IntentoFallido> guardados = new HashMap<>();
        IntentoFallidoRepository repo = mock(IntentoFallidoRepository.class);
        when(repo.findById(anyString())).thenAnswer(i -> Optional.ofNullable(guardados.get(i.<String>getArgument(0))));
        when(repo.save(any())).thenAnswer(i -> {
            IntentoFallido intento = i.getArgument(0);
            guardados.put(intento.getClave(), intento);
            return intento;
        });
        RateLimitService limite = new RateLimitService(repo);

        AuthenticationManager authManager = mock(AuthenticationManager.class);
        when(authManager.authenticate(any())).thenThrow(new BadCredentialsException("no"));

        auth = new AuthController(mock(JwtService.class), authManager, mock(UsuarioAuthRepository.class),
                mock(UsuarioRepository.class), mock(PasswordEncoder.class), mock(AuthService.class),
                mock(TokenService.class), mock(RefreshTokenService.class), mock(EmailService.class),
                limite, mock(CuentaDemoService.class), mock(AvisosSeguridadService.class));
        usuarios = new UsuarioController(usuarioService, limite);
    }

    private static MockHttpServletRequest desde(String ip) {
        MockHttpServletRequest peticion = new MockHttpServletRequest();
        peticion.setRemoteAddr(ip);
        return peticion;
    }

    private void entrar(String usuario, String ip) {
        auth.login(new LoginDto(usuario, "Clave123", false), desde(ip), new MockHttpServletResponse());
    }

    private void cambiarClave(String usuario, String ip) {
        auth.recuperarPassword(Map.of("username", usuario, "passwordAntigua", "x", "nuevaPassword", "Nueva1234"), desde(ip));
    }

    @Test
    void probarMuchosUsuariosDesdeUnaIpSeBloquea() {
        // Login y cambio de contraseña suman en el mismo contador
        for (int i = 0; i < 15; i++) {
            String usuario = "usuario" + i;
            assertThrows(BadCredentialsException.class, () -> entrar(usuario, "1.1.1.1"));
            assertThrows(SolicitudInvalidaException.class, () -> cambiarClave(usuario, "1.1.1.1"));
        }

        assertThrows(DemasiadosIntentosException.class, () -> entrar("otro", "1.1.1.1"));
        assertThrows(DemasiadosIntentosException.class, () -> cambiarClave("otro", "1.1.1.1"));
        // Los demás visitantes siguen entrando
        assertThrows(BadCredentialsException.class, () -> entrar("otro", "2.2.2.2"));
    }

    @Test
    void pedirRecuperacionParaMuchosCorreosDesdeUnaIpSeBloquea() {
        for (int i = 0; i < 15; i++) {
            auth.solicitarRecuperacion(Map.of("correo", "persona" + i + "@correo.com"), desde("1.1.1.1"));
        }
        assertThrows(DemasiadosIntentosException.class,
                () -> auth.solicitarRecuperacion(Map.of("correo", "otra@correo.com"), desde("1.1.1.1")));
        auth.solicitarRecuperacion(Map.of("correo", "otra@correo.com"), desde("2.2.2.2"));
    }

    @Test
    void registrarMuchasCuentasDesdeUnaIpSeBloquea() {
        for (int i = 0; i < 10; i++) {
            usuarios.registrar(new UsuarioRegistroDto(), desde("1.1.1.1"));
        }
        assertThrows(DemasiadosIntentosException.class,
                () -> usuarios.registrar(new UsuarioRegistroDto(), desde("1.1.1.1")));
        verify(usuarioService, times(10)).registrarUsuario(any());
    }

    /** A través de Vercel todos comparten la IP de la conexión: cada visitante tiene su límite. */
    private static MockHttpServletRequest porVercel(String visitante) {
        MockHttpServletRequest peticion = desde("7.7.7.7");
        peticion.addHeader("X-Vercel-Forwarded-For", visitante);
        return peticion;
    }

    private void entrarPorVercel(String usuario, String visitante) {
        auth.login(new LoginDto(usuario, "Clave123", false), porVercel(visitante), new MockHttpServletResponse());
    }

    @Test
    void unVisitanteBloqueadoNoBloqueaALosDemasQueLleganPorVercel() {
        for (int i = 0; i < 30; i++) {
            String usuario = "usuario" + i;
            assertThrows(BadCredentialsException.class, () -> entrarPorVercel(usuario, "1.1.1.1"));
        }
        assertThrows(DemasiadosIntentosException.class, () -> entrarPorVercel("otro", "1.1.1.1"));
        assertThrows(BadCredentialsException.class, () -> entrarPorVercel("otro", "2.2.2.2"));
    }

    @Test
    void inventarseLaIpEnCadaIntentoTambienTieneUnTope() {
        for (int i = 0; i < 300; i++) {
            String usuario = "usuario" + i;
            String ip = "10.0." + i / 250 + "." + i % 250;
            assertThrows(BadCredentialsException.class, () -> entrarPorVercel(usuario, ip));
        }
        assertThrows(DemasiadosIntentosException.class, () -> entrarPorVercel("otro", "3.3.3.3"));
    }
}
