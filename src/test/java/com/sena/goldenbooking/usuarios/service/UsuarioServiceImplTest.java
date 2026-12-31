package com.sena.goldenbooking.usuarios.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.sena.goldenbooking.auth.model.TipoToken;
import com.sena.goldenbooking.auth.service.RefreshTokenService;
import com.sena.goldenbooking.auth.service.TokenService;
import com.sena.goldenbooking.compartido.email.EmailService;
import com.sena.goldenbooking.usuarios.dto.UsuarioRegistroDto;
import com.sena.goldenbooking.usuarios.mapper.UsuarioMapper;
import com.sena.goldenbooking.usuarios.model.Direccion;
import com.sena.goldenbooking.usuarios.model.Documento;
import com.sena.goldenbooking.usuarios.model.EstadoUsuario;
import com.sena.goldenbooking.usuarios.model.Usuario;
import com.sena.goldenbooking.usuarios.model.UsuarioAuth;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;
import com.sena.goldenbooking.usuarios.repository.UsuarioRepository;

/** Pruebas unitarias (sin Spring ni Mongo) del orden y el rollback del registro. */
class UsuarioServiceImplTest {

    private UsuarioRepository userRepo;
    private UsuarioAuthRepository authRepo;
    private EmailService emailService;
    private TokenService tokenService;
    private UsuarioServiceImpl service;

    @BeforeEach
    void setUp() {
        userRepo = mock(UsuarioRepository.class);
        authRepo = mock(UsuarioAuthRepository.class);
        emailService = mock(EmailService.class);
        tokenService = mock(TokenService.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenReturn("hash");
        service = new UsuarioServiceImpl(userRepo, authRepo, mock(UsuarioMapper.class),
                encoder, emailService, tokenService, mock(RefreshTokenService.class),
                mock(com.sena.goldenbooking.reservas.service.ReservasPorDocumentoService.class),
                mock(com.sena.goldenbooking.auditoria.AuditoriaService.class),
                mock(com.sena.goldenbooking.auth.service.AvisosSeguridadService.class),
                mock(com.sena.goldenbooking.auth.service.ConfirmacionPassword.class));

        when(userRepo.save(any(Usuario.class))).thenAnswer(inv -> {
            Usuario u = inv.getArgument(0);
            u.setId("u1");
            return u;
        });
        when(tokenService.generarToken(anyString(), any())).thenReturn("token");
    }

    private UsuarioRegistroDto dto() {
        return UsuarioRegistroDto.builder()
                .nombre("Ana").apellido("Paz")
                .documento(new Documento("CC", "123"))
                .email("ana@test.com").username("anapaz").password("LunaCampoRio7")
                .direccion(new Direccion("10", "20", "Bogotá", "Colombia"))
                .build();
    }

    @Test
    void enviaElCorreoSoloDespuesDeGuardarLasCredenciales() {
        service.registrarUsuario(dto());

        InOrder orden = inOrder(authRepo, emailService);
        orden.verify(authRepo).save(any(UsuarioAuth.class));
        orden.verify(emailService).enviarCorreoVerificacion("ana@test.com", "token");
    }

    @Test
    void siFallanLasCredencialesSeBorraElPerfilYNoSeEnviaCorreo() {
        when(authRepo.save(any(UsuarioAuth.class))).thenThrow(new RuntimeException("Mongo caído"));

        assertThrows(RuntimeException.class, () -> service.registrarUsuario(dto()));

        verify(userRepo).deleteById("u1");
        verify(tokenService, never()).generarToken(anyString(), any(TipoToken.class));
        verify(emailService, never()).enviarCorreoVerificacion(anyString(), anyString());
    }

    @Test
    void laCuentaNuevaQuedaActivaAunqueElClienteMandeOtroEstado() {
        UsuarioRegistroDto datos = dto();
        datos.setEstado(EstadoUsuario.INACTIVO);
        service.registrarUsuario(datos);
        verify(userRepo).save(org.mockito.ArgumentMatchers.argThat(u -> u.getEstado() == EstadoUsuario.ACTIVO));
    }

    @Test
    void noAceptaUnaPasswordFacilDeAdivinar() {
        UsuarioRegistroDto datos = dto();
        datos.setPassword("Colombia123");
        assertThrows(com.sena.goldenbooking.compartido.exception.SolicitudInvalidaException.class,
                () -> service.registrarUsuario(datos));
        verify(userRepo, never()).save(any(Usuario.class));
    }

    @Test
    void exigeCiudadYPais() {
        UsuarioRegistroDto datos = dto();
        datos.setDireccion(new Direccion("10", "20", " ", "Colombia"));
        assertThrows(com.sena.goldenbooking.compartido.exception.SolicitudInvalidaException.class,
                () -> service.registrarUsuario(datos));
        verify(userRepo, never()).save(any(Usuario.class));
    }

    @Test
    void elAdminCreaCuentasConElRolElegidoYaVerificadasSinCorreo() {
        service.crearPorAdmin(dto(), com.sena.goldenbooking.usuarios.model.Rol.ROL_ADMIN);

        verify(authRepo).save(org.mockito.ArgumentMatchers.argThat(
                a -> a.getRls().equals(List.of(com.sena.goldenbooking.usuarios.model.Rol.ROL_ADMIN))));
        verify(userRepo).save(org.mockito.ArgumentMatchers.argThat(Usuario::isVerificado));
        verify(emailService, never()).enviarCorreoVerificacion(anyString(), anyString());
    }

    @Test
    void elRegistroPublicoSiempreEsClienteSinVerificar() {
        service.registrarUsuario(dto());
        verify(authRepo).save(org.mockito.ArgumentMatchers.argThat(
                a -> a.getRls().equals(List.of(com.sena.goldenbooking.usuarios.model.Rol.ROL_CLIENTE))));
        verify(userRepo).save(org.mockito.ArgumentMatchers.argThat(u -> !u.isVerificado()));
    }
}
