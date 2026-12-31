package com.sena.goldenbooking.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.sena.goldenbooking.AplicacionSinBase;
import com.sena.goldenbooking.auth.model.TipoToken;
import com.sena.goldenbooking.auth.model.TokenVerificacion;
import com.sena.goldenbooking.auth.repository.TokenVerificacionRepository;
import com.sena.goldenbooking.cargos.model.Cargo;
import com.sena.goldenbooking.cargos.model.EstadoCargo;
import com.sena.goldenbooking.cargos.repository.CargoRepository;
import com.sena.goldenbooking.compartido.email.EmailService;
import com.sena.goldenbooking.compartido.web.Visitante;
import com.sena.goldenbooking.security.Huella;
import com.sena.goldenbooking.security.JwtService;
import com.sena.goldenbooking.usuarios.model.EstadoUsuario;
import com.sena.goldenbooking.usuarios.model.Rol;
import com.sena.goldenbooking.usuarios.model.Usuario;
import com.sena.goldenbooking.usuarios.model.UsuarioAuth;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;
import com.sena.goldenbooking.usuarios.repository.UsuarioRepository;

/** Qué queda anotado y a quién se le avisa, con la aplicación completa. */
@AplicacionSinBase
class AuditoriaTest {

    private static final String CORREO = "jefe@correo.com";

    @Autowired private WebApplicationContext contexto;
    @Autowired private JwtService jwt;
    @Autowired private PasswordEncoder encoder;
    @Autowired private EmailService email;
    @Autowired private AuditoriaRepository registros;
    @Autowired private UsuarioAuthRepository authRepo;
    @Autowired private UsuarioRepository usuarioRepo;
    @Autowired private CargoRepository cargoRepo;
    @Autowired private TokenVerificacionRepository tokenRepo;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(registros, email, cargoRepo);
        mvc = MockMvcBuilders.webAppContextSetup(contexto)
                .addFilters(contexto.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class)).build();
        conRol(Rol.ROL_ADMIN);
    }

    private void conRol(Rol rol) {
        UsuarioAuth auth = new UsuarioAuth("j1", "jefe", encoder.encode("LunaCampoRio7"), List.of(rol));
        Usuario perfil = Usuario.builder().id("j1").nomUsr("Jefe").apellUsr("Paz").correo(CORREO)
                .estado(EstadoUsuario.ACTIVO).verificado(true).build();
        when(authRepo.findByUser("jefe")).thenReturn(Optional.of(auth));
        when(authRepo.findById("j1")).thenReturn(Optional.of(auth));
        when(usuarioRepo.findById("j1")).thenReturn(Optional.of(perfil));
        when(usuarioRepo.findByCorreo(CORREO)).thenReturn(Optional.of(perfil));
    }

    private int pedir(String metodo, String ruta, String cuerpo) throws Exception {
        var peticion = MockMvcRequestBuilders.request(HttpMethod.valueOf(metodo), ruta)
                .header("X-Vercel-Forwarded-For", "190.24.1.2")
                .header("X-Vercel-IP-City", "Bogot%C3%A1").header("X-Vercel-IP-Country", "CO")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/143.0 Safari/537.36");
        if (cuerpo == null) {
            peticion.header("Authorization", "Bearer " + jwt.generarToken("jefe", List.of(), "Jefe", "Paz", "j1"));
        } else {
            peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo.replace('\'', '"'));
        }
        return mvc.perform(peticion).andReturn().getResponse().getStatus();
    }

    private RegistroAuditoria anotado() {
        ArgumentCaptor<RegistroAuditoria> guardado = ArgumentCaptor.forClass(RegistroAuditoria.class);
        verify(registros).save(guardado.capture());
        return guardado.getValue();
    }

    @Test
    void alEntrarUnAdministradorSeAnotaYSeLeAvisa() throws Exception {
        assertThat(pedir("POST", "/auth/login", "{'username':'jefe','password':'LunaCampoRio7'}")).isEqualTo(200);

        assertThat(anotado()).extracting("accion", "autor", "ip")
                .containsExactly(AccionAuditada.INGRESO_PERSONAL, "jefe", "190.24.1.2");
        verify(email).enviarAvisoIngresoAdmin(CORREO, "jefe", new Visitante("Bogotá, Colombia", "Chrome en Windows"));
    }

    @Test
    void elIngresoDeRecepcionSeAnotaSinCorreoYElDeUnClienteNoSeAnota() throws Exception {
        conRol(Rol.ROL_RECEPCION);
        pedir("POST", "/auth/login", "{'username':'jefe','password':'LunaCampoRio7'}");
        verify(registros).save(any());

        reset(registros);
        conRol(Rol.ROL_CLIENTE);
        assertThat(pedir("POST", "/auth/login", "{'username':'jefe','password':'LunaCampoRio7'}")).isEqualTo(200);
        verify(registros, never()).save(any());
        verify(email, never()).enviarAvisoIngresoAdmin(any(), any(), any());
    }

    @Test
    void siElRegistroFallaIgualSePuedeEntrar() throws Exception {
        when(registros.save(any())).thenThrow(new IllegalStateException("sin espacio"));
        assertThat(pedir("POST", "/auth/login", "{'username':'jefe','password':'LunaCampoRio7'}")).isEqualTo(200);
    }

    @Test
    void alCambiarLaPasswordSeAnotaYSeAvisa() throws Exception {
        assertThat(pedir("POST", "/auth/recuperar-password",
                "{'username':'jefe','passwordAntigua':'LunaCampoRio7','nuevaPassword':'MesaVerdeSol4'}")).isEqualTo(200);

        RegistroAuditoria registro = anotado();
        assertThat(registro.getAccion()).isEqualTo(AccionAuditada.PASSWORD_CAMBIADA);
        assertThat(registro.toString()).doesNotContain("LunaCampoRio7", "MesaVerdeSol4");
        verify(email).enviarAvisoPasswordCambiada(CORREO, "jefe");
    }

    @Test
    void unaPasswordFacilNoGastaElEnlaceDelCorreo() throws Exception {
        TokenVerificacion token = TokenVerificacion.builder().token(Huella.de("enlace")).correo(CORREO)
                .tipo(TipoToken.RECUPERACION_PASSWORD).build();
        when(tokenRepo.findByToken(Huella.de("enlace"))).thenReturn(Optional.of(token));

        assertThat(pedir("POST", "/auth/restablecer-password", "{'token':'enlace','nuevaPassword':'Colombia123'}")).isEqualTo(400);
        verify(tokenRepo, never()).delete(any());
        verify(email, never()).enviarAvisoPasswordCambiada(anyString(), anyString());

        assertThat(pedir("POST", "/auth/restablecer-password", "{'token':'enlace','nuevaPassword':'MesaVerdeSol4'}")).isEqualTo(200);
        verify(tokenRepo).delete(token);
        verify(email).enviarAvisoPasswordCambiada(eq(CORREO), contains("jefe"));
    }

    @Test
    void borrarAlgoQuedaAnotadoSoloSiSeBorro() throws Exception {
        pedir("DELETE", "/api/cargos/c1", null); // no existe
        verify(registros, never()).save(any());

        when(cargoRepo.findById("c1")).thenReturn(Optional.of(
                Cargo.builder().id("c1").estado(EstadoCargo.PENDIENTE).build()));
        assertThat(pedir("DELETE", "/api/cargos/c1", null)).isEqualTo(204);
        assertThat(anotado()).extracting("accion", "autor", "objetivo")
                .containsExactly(AccionAuditada.ELIMINACION, "jefe", "/api/cargos/c1");
    }

    @Test
    void registrarSinPeticionNiSesionNoFalla() {
        assertDoesNotThrow(() -> new AuditoriaService(registros).registrar(AccionAuditada.ELIMINACION, "x", null));
    }
}
