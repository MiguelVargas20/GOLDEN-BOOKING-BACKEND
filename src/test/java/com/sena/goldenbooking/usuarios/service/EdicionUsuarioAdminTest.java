package com.sena.goldenbooking.usuarios.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.sena.goldenbooking.auditoria.AccionAuditada;
import com.sena.goldenbooking.auditoria.AuditoriaService;
import com.sena.goldenbooking.auth.service.RefreshTokenService;
import com.sena.goldenbooking.auth.service.TokenService;
import com.sena.goldenbooking.auth.service.AvisosSeguridadService;
import com.sena.goldenbooking.auth.service.ConfirmacionPassword;
import com.sena.goldenbooking.compartido.email.EmailService;
import com.sena.goldenbooking.compartido.exception.ConflictoDeNegocioException;
import com.sena.goldenbooking.compartido.exception.RecursoNoEncontradoException;
import com.sena.goldenbooking.compartido.exception.SolicitudInvalidaException;
import com.sena.goldenbooking.reservas.service.ReservasPorDocumentoService;
import com.sena.goldenbooking.usuarios.dto.UsuarioDto;
import com.sena.goldenbooking.usuarios.mapper.UsuarioMapperImpl;
import com.sena.goldenbooking.usuarios.model.Documento;
import com.sena.goldenbooking.usuarios.model.EstadoUsuario;
import com.sena.goldenbooking.usuarios.model.Rol;
import com.sena.goldenbooking.usuarios.model.Usuario;
import com.sena.goldenbooking.usuarios.model.UsuarioAuth;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;
import com.sena.goldenbooking.usuarios.repository.UsuarioRepository;

/** Edición completa de un usuario por el ADMIN. */
class EdicionUsuarioAdminTest {

    private UsuarioRepository userRepo;
    private UsuarioAuthRepository authRepo;
    private ReservasPorDocumentoService reservasPorDocumento;
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final AvisosSeguridadService avisos = mock(AvisosSeguridadService.class);
    private final ConfirmacionPassword confirmacion = mock(ConfirmacionPassword.class);
    private UsuarioServiceImpl service;
    private Usuario usuario;
    private UsuarioAuth auth;

    @BeforeEach
    void setUp() {
        userRepo = mock(UsuarioRepository.class);
        authRepo = mock(UsuarioAuthRepository.class);
        reservasPorDocumento = mock(ReservasPorDocumentoService.class);
        service = new UsuarioServiceImpl(userRepo, authRepo, new UsuarioMapperImpl(), mock(PasswordEncoder.class),
                mock(EmailService.class), mock(TokenService.class), mock(RefreshTokenService.class), reservasPorDocumento, auditoria,
                avisos, confirmacion);

        Documento doc = new Documento();
        doc.setTipo("CC");
        doc.setNumeroD("100000");
        usuario = Usuario.builder().id("u1").nomUsr("Ana").apellUsr("Gómez").correo("ana@test.com")
                .docId(doc).estado(EstadoUsuario.ACTIVO).build();
        auth = new UsuarioAuth();
        auth.setId("u1");
        auth.setUser("ana");
        auth.setRls(List.of(Rol.ROL_CLIENTE));

        when(userRepo.findById("u1")).thenReturn(Optional.of(usuario));
        when(authRepo.findById("u1")).thenReturn(Optional.of(auth));
        when(userRepo.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static Documento documento(String numero) {
        Documento d = new Documento();
        d.setTipo("CC");
        d.setNumeroD(numero);
        return d;
    }

    @Test
    void recepcionEncuentraClientesPeroNoCuentasDelPersonal() {
        when(userRepo.findByDocNum("100000")).thenReturn(Optional.of(usuario));
        assertEquals("u1", service.obtenerClientePorDocNum("100000").getId());

        for (Rol rol : List.of(Rol.ROL_ADMIN, Rol.ROL_RECEPCION)) {
            auth.setRls(List.of(rol));
            assertThrows(RecursoNoEncontradoException.class, () -> service.obtenerClientePorDocNum("100000"));
        }
    }

    @Test
    void cambiarElDocumentoTrasladaLasReservas() {
        UsuarioDto cambios = UsuarioDto.builder().documento(documento(" 200000 ")).build();

        UsuarioDto r = service.actualizarUsuario("u1", cambios, "admin");

        assertEquals("200000", r.getDocumento().getNumeroD());
        verify(reservasPorDocumento).trasladarDocumento("100000", "200000");
    }

    @Test
    void documentoRepetidoSeRechazaSinTocarReservas() {
        when(userRepo.existsByDocNum("200000")).thenReturn(true);
        assertThrows(ConflictoDeNegocioException.class,
                () -> service.actualizarUsuario("u1", UsuarioDto.builder().documento(documento("200000")).build(), "admin"));
        verify(reservasPorDocumento, never()).trasladarDocumento(anyString(), anyString());
    }

    @Test
    void correoDeOtroUsuarioSeRechaza() {
        when(userRepo.existsByCorreo("otro@test.com")).thenReturn(true);
        assertThrows(ConflictoDeNegocioException.class,
                () -> service.actualizarUsuario("u1", UsuarioDto.builder().email("otro@test.com").build(), "admin"));
    }

    @Test
    void elAdminPuedeCambiarElRol() {
        UsuarioDto r = service.actualizarUsuario("u1",
                UsuarioDto.builder().roles(List.of(Rol.ROL_ADMIN, Rol.ROL_ADMIN)).build(), "admin");
        assertEquals(List.of(Rol.ROL_ADMIN), r.getRoles());
        verify(authRepo).save(auth);
    }

    @Test
    void unAdminNoSeQuitaSuRolNiSeDesactiva() {
        auth.setRls(List.of(Rol.ROL_ADMIN));
        assertThrows(ConflictoDeNegocioException.class,
                () -> service.actualizarUsuario("u1", UsuarioDto.builder().roles(List.of(Rol.ROL_CLIENTE)).build(), "ana"));
        assertThrows(ConflictoDeNegocioException.class,
                () -> service.actualizarUsuario("u1", UsuarioDto.builder().estado(EstadoUsuario.INACTIVO).build(), "ana"));
    }

    @Test
    void quedaAnotadoCambiarElRolDesactivarYEliminar() {
        service.actualizarUsuario("u1", UsuarioDto.builder().roles(List.of(Rol.ROL_RECEPCION)).build(), "admin");
        verify(auditoria).registrar(AccionAuditada.ROLES_CAMBIADOS, "ana", "[ROL_CLIENTE] -> [ROL_RECEPCION]");

        service.actualizarUsuario("u1", UsuarioDto.builder().estado(EstadoUsuario.INACTIVO).build(), "admin");
        verify(auditoria).registrar(AccionAuditada.CUENTA_DESACTIVADA, "ana", null);

        when(userRepo.existsById("u1")).thenReturn(true);
        service.eliminarUsuario("u1");
        verify(auditoria).registrar(AccionAuditada.CUENTA_ELIMINADA, "ana", null);
    }

    @Test
    void guardarSinCambiarRolNiEstadoNoAnotaNada() {
        service.actualizarUsuario("u1", UsuarioDto.builder().nombre("Ana María")
                .roles(List.of(Rol.ROL_CLIENTE)).estado(EstadoUsuario.ACTIVO).build(), "admin");
        verifyNoInteractions(auditoria);
    }

    @Test
    void validaLosCampos() {
        assertThrows(SolicitudInvalidaException.class,
                () -> service.actualizarUsuario("u1", UsuarioDto.builder().email("no-es-correo").build(), "admin"));
        assertThrows(SolicitudInvalidaException.class,
                () -> service.actualizarUsuario("u1", UsuarioDto.builder().telefono("12ab").build(), "admin"));
        assertThrows(SolicitudInvalidaException.class,
                () -> service.actualizarUsuario("u1", UsuarioDto.builder().nombre("  ").build(), "admin"));
        assertThrows(SolicitudInvalidaException.class, () -> service.actualizarUsuario("u1",
                UsuarioDto.builder().fechaNacimiento(java.time.LocalDate.now().plusDays(1)).build(), "admin"));
    }

    @Test
    void siElAdminCambiaUnCorreoSeAvisaAlAnterior() {
        service.actualizarUsuario("u1", UsuarioDto.builder().email("ana@nuevo.com").build(), "admin");
        verify(avisos).correoCambiado("ana", "ana@test.com", "ana@nuevo.com");
    }

    @Test
    void elAdminNoCambiaSuPropioCorreoSinPassword() {
        assertThrows(SolicitudInvalidaException.class,
                () -> service.actualizarUsuario("u1", UsuarioDto.builder().email("ana@nuevo.com").build(), "ana"));
        verify(userRepo, never()).save(any());

        // Con el mismo correo (así lo manda el formulario) sí puede editar lo demás
        service.actualizarUsuario("u1", UsuarioDto.builder().email("ANA@test.com").telefono("3001234567").build(), "ana");
        verifyNoInteractions(avisos);
    }

    // ── Perfil propio (PATCH /api/usuarios/perfil/{id}) ─────────────────

    @Test
    void elPerfilActualizaContactoDireccionYFecha() {
        UsuarioDto r = service.actualizarPerfil("u1", java.util.Map.of(
                "telefono", "3001234567", "ciudad", " Medellín ", "pais", "Colombia", "calle", "",
                "fechaNacimiento", "1990-05-10"), "ana");

        assertEquals("3001234567", r.getTelefono());
        assertEquals("Medellín", r.getDireccion().getCd());
        assertEquals(null, r.getDireccion().getCll());
        assertEquals(java.time.LocalDate.of(1990, 5, 10), r.getFechaNacimiento());
    }

    @Test
    void elPerfilNoAceptaCorreoAjenoNiFechaInvalidaNiCambiaElDocumento() {
        when(userRepo.existsByCorreo("otro@test.com")).thenReturn(true);
        assertThrows(ConflictoDeNegocioException.class,
                () -> service.actualizarPerfil("u1", java.util.Map.of("correo", "otro@test.com"), "ana"));
        assertThrows(SolicitudInvalidaException.class,
                () -> service.actualizarPerfil("u1", java.util.Map.of("fechaNacimiento", "10/05/1990"), "ana"));

        service.actualizarPerfil("u1", java.util.Map.of("documento", "999999"), "ana");
        assertEquals("100000", usuario.getDocId().getNumeroD());
        verify(reservasPorDocumento, never()).trasladarDocumento(anyString(), anyString());
    }
}
