package com.sena.goldenbooking.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.sena.goldenbooking.AplicacionSinBase;
import com.sena.goldenbooking.auditoria.AccionAuditada;
import com.sena.goldenbooking.auditoria.AuditoriaRepository;
import com.sena.goldenbooking.auth.model.IntentoFallido;
import com.sena.goldenbooking.auth.repository.IntentoFallidoRepository;
import com.sena.goldenbooking.compartido.email.EmailService;
import com.sena.goldenbooking.security.JwtService;
import com.sena.goldenbooking.usuarios.model.EstadoUsuario;
import com.sena.goldenbooking.usuarios.model.Rol;
import com.sena.goldenbooking.usuarios.model.Usuario;
import com.sena.goldenbooking.usuarios.model.UsuarioAuth;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;
import com.sena.goldenbooking.usuarios.repository.UsuarioRepository;

/** Una sesión abierta no basta para quedarse con la cuenta cambiándole el correo. */
@AplicacionSinBase
class CambioDeCorreoTest {

    private static final String PASSWORD = "LunaCampoRio7";

    @Autowired private WebApplicationContext contexto;
    @Autowired private JwtService jwt;
    @Autowired private PasswordEncoder encoder;
    @Autowired private EmailService email;
    @Autowired private AuditoriaRepository registros;
    @Autowired private IntentoFallidoRepository intentos;
    @Autowired private UsuarioAuthRepository authRepo;
    @Autowired private UsuarioRepository usuarioRepo;

    private final Map<String, IntentoFallido> contadores = new HashMap<>();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(registros, email, intentos, authRepo, usuarioRepo);
        mvc = MockMvcBuilders.webAppContextSetup(contexto)
                .addFilters(contexto.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class)).build();
        UsuarioAuth auth = new UsuarioAuth("a1", "ana", encoder.encode(PASSWORD), List.of(Rol.ROL_CLIENTE));
        when(authRepo.findByUser("ana")).thenReturn(Optional.of(auth));
        when(authRepo.findById("a1")).thenReturn(Optional.of(auth));
        when(usuarioRepo.findById("a1")).thenAnswer(i -> Optional.of(Usuario.builder().id("a1").nomUsr("Ana").apellUsr("Paz")
                .correo("ana@correo.com").estado(EstadoUsuario.ACTIVO).verificado(true).build()));
        when(usuarioRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(usuarioRepo.existsByCorreo("ocupado@correo.com")).thenReturn(true);
        when(intentos.findById(anyString())).thenAnswer(i -> Optional.ofNullable(contadores.get(i.<String>getArgument(0))));
        when(intentos.save(any())).thenAnswer(i -> {
            IntentoFallido intento = i.getArgument(0);
            contadores.put(intento.getClave(), intento);
            return intento;
        });
    }

    private MockHttpServletResponse guardar(String cuerpo) throws Exception {
        MockHttpServletResponse respuesta = mvc.perform(MockMvcRequestBuilders.patch("/api/usuarios/perfil/a1")
                .header("Authorization", "Bearer " + jwt.generarToken("ana", List.of(), "Ana", "Paz", "a1"))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo.replace('\'', '"'))).andReturn().getResponse();
        respuesta.setCharacterEncoding("UTF-8");
        return respuesta;
    }

    @Test
    void sinPasswordOConUnaMalaNoSeCambia() throws Exception {
        MockHttpServletResponse sin = guardar("{'correo':'ladron@malo.com'}");
        assertThat(sin.getStatus()).isEqualTo(400);
        assertThat(sin.getContentAsString()).contains("Escribe tu contraseña actual");
        assertThat(guardar("{'correo':'ladron@malo.com','passwordActual':'otra'}").getStatus()).isEqualTo(400);

        verify(usuarioRepo, never()).save(any());
        verify(email, never()).enviarAvisoCorreoCambiado(any(), any(), any());
    }

    @Test
    void conLaPasswordSeCambiaSeAnotaYSeAvisaAlCorreoAnterior() throws Exception {
        MockHttpServletResponse respuesta = guardar("{'correo':'ana@nuevo.com','passwordActual':'" + PASSWORD + "'}");

        assertThat(respuesta.getStatus()).isEqualTo(200);
        assertThat(respuesta.getContentAsString()).contains("ana@nuevo.com").doesNotContain(PASSWORD);
        verify(email).enviarAvisoCorreoCambiado("ana@correo.com", "ana", "ana@nuevo.com");
        verify(registros).save(argThat(r -> r.getAccion() == AccionAuditada.CORREO_CAMBIADO
                && r.getDetalle().equals("ana@correo.com -> ana@nuevo.com") && !r.toString().contains(PASSWORD)));
    }

    @Test
    void siElCorreoEsElMismoNoSePideNada() throws Exception {
        assertThat(guardar("{'correo':'Ana@correo.com','telefono':'3001234567'}").getStatus()).isEqualTo(200);
        verify(email, never()).enviarAvisoCorreoCambiado(any(), any(), any());
        verify(registros, never()).save(any());
    }

    @Test
    void sinLaPasswordNoSePuedeAveriguarQueCorreosExisten() throws Exception {
        String mala = "'passwordActual':'otra'}";
        for (String correo : List.of("ocupado@correo.com", "libre@correo.com")) {
            MockHttpServletResponse respuesta = guardar("{'correo':'" + correo + "'," + mala);
            assertThat(respuesta.getStatus()).isEqualTo(400);
            assertThat(respuesta.getContentAsString()).contains("La contraseña no es correcta.");
        }
        verify(usuarioRepo, never()).existsByCorreo(anyString());

        assertThat(guardar("{'correo':'ocupado@correo.com','passwordActual':'" + PASSWORD + "'}").getStatus()).isEqualTo(409);
    }

    @Test
    void trasCincoFallosSeBloqueaAunqueLaSextaSeaLaBuena() throws Exception {
        for (int i = 0; i < 5; i++) guardar("{'correo':'ladron@malo.com','passwordActual':'mala" + i + "'}");

        assertThat(guardar("{'correo':'ladron@malo.com','passwordActual':'" + PASSWORD + "'}").getStatus()).isEqualTo(429);
        assertThat(contadores).containsOnlyKeys("login:ana");
        verify(usuarioRepo, never()).save(any());
    }
}
