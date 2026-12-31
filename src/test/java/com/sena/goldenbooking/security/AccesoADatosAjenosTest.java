package com.sena.goldenbooking.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.sena.goldenbooking.AplicacionSinBase;
import com.sena.goldenbooking.calificaciones.model.Calificacion;
import com.sena.goldenbooking.calificaciones.repository.CalificacionRepository;
import com.sena.goldenbooking.cargos.model.Cargo;
import com.sena.goldenbooking.cargos.model.EstadoCargo;
import com.sena.goldenbooking.cargos.repository.CargoRepository;
import com.sena.goldenbooking.mensajes.model.Mensaje;
import com.sena.goldenbooking.mensajes.repository.MensajeRepository;
import com.sena.goldenbooking.notificaciones.model.Notificacion;
import com.sena.goldenbooking.notificaciones.repository.NotificacionRepository;
import com.sena.goldenbooking.reservas.model.EstadoReserva;
import com.sena.goldenbooking.reservas.model.TipoReserva;
import com.sena.goldenbooking.reservasdeportivas.model.ReservaDeporte;
import com.sena.goldenbooking.reservasdeportivas.repository.ReservaDeporteRepository;
import com.sena.goldenbooking.reservashoteleras.model.ReservaHotel;
import com.sena.goldenbooking.reservashoteleras.repository.ReservaHotelRepository;
import com.sena.goldenbooking.usuarios.model.Documento;
import com.sena.goldenbooking.usuarios.model.EstadoUsuario;
import com.sena.goldenbooking.usuarios.model.Rol;
import com.sena.goldenbooking.usuarios.model.Usuario;
import com.sena.goldenbooking.usuarios.model.UsuarioAuth;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;
import com.sena.goldenbooking.usuarios.repository.UsuarioRepository;

/**
 * Un cliente nunca llega a los datos de otro. Todo en la base es de Ana y quien pregunta es
 * Beto, otro cliente. Pasa por la aplicación completa: seguridad, controllers y servicios reales.
 *
 * MongoDB no tiene reglas por fila (como RLS en PostgreSQL): esta prueba es la que avisa si a
 * un endpoint se le olvida revisar el dueño.
 */
@AplicacionSinBase
class AccesoADatosAjenosTest {

    private static final String DOC_ANA = "1110001110";
    private static final String DOC_BETO = "2220002220";
    private static final String CORREO_ANA = "ana@correo.com";
    private static final String CORREO_BETO = "beto@correo.com";
    /** Va en cada dato de Ana: si aparece en una respuesta a Beto, hay una fuga. */
    private static final String SECRETO = "secreto-de-ana";

    /** Sin sesión. No devuelven datos personales a quien no los tenga ya. */
    private static final List<String> PUBLICOS = List.of(
            "POST /auth/login", "POST /auth/demo", "POST /auth/refresh", "POST /auth/logout",
            "POST /auth/recuperar-password", "GET /auth/verificar-cuenta",
            "POST /auth/solicitar-recuperacion", "POST /auth/restablecer-password",
            "POST /api/usuarios/registro",
            "GET /api/espacios-deportivos/{id}/imagen", "GET /api/eventos/{id}/imagen",
            "GET /api/habitaciones/{id}/imagen", "GET /api/habitaciones/{id}/imagenes/{imagenId}");

    /** Catálogos iguales para todos: no tienen datos de clientes. */
    private static final List<String> CATALOGO = List.of(
            "GET /api/espacios-deportivos", "GET /api/espacios-deportivos/{id}",
            "GET /api/habitaciones", "GET /api/habitaciones/{id}", "GET /api/habitaciones/disponibles",
            "GET /api/habitaciones/estado/{estado}", "GET /api/habitaciones/tipo/{idTipo}",
            "GET /api/tipohabitaciones", "GET /api/tipohabitaciones/{id}",
            "GET /api/eventos/proximos", "GET /api/calificaciones/resumen");

    /** Para cualquier cliente, pero salen de datos de otros: no pueden decir de quién son. */
    private static final List<String> ANONIMOS = List.of(
            "GET /api/reservas/deporte/ocupadas",
            "GET /api/reservas/hotel/habitacion/{idHabitacion}/ocupadas",
            "GET /api/calificaciones");

    /** Cada quien ve lo suyo: el dueño sale de la sesión, no de la petición. */
    private static final List<String> LO_MIO = List.of(
            "GET /api/reservas/deporte/mis-reservas", "GET /api/reservas/hotel/mis-reservas",
            "GET /api/cargos/mios", "GET /api/contacto/mios",
            "GET /api/notificaciones", "GET /api/calificaciones/mias",
            // Con el id de una reserva ajena no dan error: devuelven la lista vacía
            "GET /api/reservas/deporte/reserva/{idReserva}", "GET /api/reservas/hotel/reserva/{idReserva}");

    /** También salen de la sesión, pero solo devuelven un número o la membresía propia. */
    private static final List<String> LO_MIO_SIN_LISTA = List.of(
            "GET /api/contacto/mios/no-vistas/count", "GET /api/notificaciones/no-leidas/count",
            "PATCH /api/notificaciones/leidas", "GET /api/membresias/mia");

    /** Crean algo a nombre de quien tiene la sesión. */
    private static final List<String> CREAR = List.of(
            "POST /api/reservas/deporte", "POST /api/reservas/hotel", "POST /api/contacto");

    /** Con el id de algo ajeno: siempre 403. Ver conElIdDeOtroClienteNoSePuede. */
    private static final List<String> CON_DUENO = Stream.concat(
            Stream.of("deporte", "hotel").flatMap(tipo -> Stream.of("GET ", "PUT ", "PATCH ")
                    .flatMap(metodo -> metodo.equals("PATCH ")
                            ? Stream.of("/cancelar", "/reprogramar", "/miembros").map(a -> metodo + "/api/reservas/" + tipo + "/{id}" + a)
                            : Stream.of(metodo + "/api/reservas/" + tipo + "/{id}"))),
            Stream.of("GET /api/usuarios/perfil/{id}", "PATCH /api/usuarios/perfil/{id}",
                    "PATCH /api/notificaciones/{id}/leida", "PATCH /api/contacto/{id}/respuesta-vista",
                    "POST /api/calificaciones")).toList();

    /** Del administrador o de recepción: un cliente recibe 403. */
    private static final List<String> PERSONAL = List.of(
            "GET /api/dashboard", "GET /api/calendario/semana",
            "GET /api/reportes", "GET /api/reportes/excel", "GET /api/reportes/pdf",
            "GET /api/usuarios", "POST /api/usuarios", "GET /api/usuarios/{id}", "PUT /api/usuarios/{id}",
            "DELETE /api/usuarios/{id}", "GET /api/usuarios/doc/{docNum}",
            "GET /api/cargos/cuenta/{documento}", "PATCH /api/cargos/cuenta/{documento}/pagar",
            "GET /api/cargos/pendientes", "POST /api/cargos", "PATCH /api/cargos/{id}/pagar", "DELETE /api/cargos/{id}",
            "GET /api/contacto", "GET /api/contacto/no-leidos/count",
            "PATCH /api/contacto/{id}/leido", "PATCH /api/contacto/{id}/responder",
            "GET /api/membresias/config", "PUT /api/membresias/config",
            "GET /api/membresias/socios", "PATCH /api/membresias/socios/{idUsuario}",
            "GET /api/reservas/deporte", "GET /api/reservas/deporte/resumen", "PATCH /api/reservas/deporte/{id}/confirmar",
            "GET /api/reservas/hotel", "GET /api/reservas/hotel/resumen", "PATCH /api/reservas/hotel/{id}/confirmar",
            "GET /api/eventos", "POST /api/eventos", "PUT /api/eventos/{id}", "DELETE /api/eventos/{id}",
            "POST /api/eventos/{id}/imagen", "DELETE /api/eventos/{id}/imagen",
            "POST /api/espacios-deportivos", "PUT /api/espacios-deportivos/{id}", "DELETE /api/espacios-deportivos/{id}",
            "PATCH /api/espacios-deportivos/{id}/estado",
            "POST /api/espacios-deportivos/{id}/imagen", "DELETE /api/espacios-deportivos/{id}/imagen",
            "POST /api/habitaciones", "PUT /api/habitaciones/{id}", "DELETE /api/habitaciones/{id}",
            "PATCH /api/habitaciones/{id}/estado",
            "POST /api/habitaciones/{id}/imagen", "DELETE /api/habitaciones/{id}/imagen",
            "POST /api/habitaciones/{id}/imagenes", "DELETE /api/habitaciones/{id}/imagenes/{imagenId}",
            "PATCH /api/habitaciones/{id}/imagenes/{imagenId}/portada",
            "POST /api/tipohabitaciones", "PUT /api/tipohabitaciones/{id}", "DELETE /api/tipohabitaciones/{id}");

    @Autowired private WebApplicationContext contexto;
    @Autowired @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping rutas;
    @Autowired private JwtService jwt;
    @Autowired private UsuarioAuthRepository authRepo;
    @Autowired private UsuarioRepository usuarioRepo;
    @Autowired private ReservaDeporteRepository deporteRepo;
    @Autowired private ReservaHotelRepository hotelRepo;
    @Autowired private NotificacionRepository notificacionRepo;
    @Autowired private MensajeRepository mensajeRepo;
    @Autowired private CargoRepository cargoRepo;
    @Autowired private CalificacionRepository calificacionRepo;

    private MockMvc mvc;

    @BeforeEach
    void todoLoGuardadoEsDeAna() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto)
                .addFilters(contexto.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class)).build();
        cliente("ana", DOC_ANA, CORREO_ANA);
        cliente("beto", DOC_BETO, CORREO_BETO);

        LocalDateTime manana = LocalDateTime.now().plusDays(1);
        ReservaDeporte deporte = ReservaDeporte.builder().idReservaDeporte("x1").idReserva("p1").docUsuario(DOC_ANA)
                .espacioId("e1").tipoCancha("Tenis").implementosAlquilados(SECRETO)
                .fechaReserva(manana).fechaFinReserva(manana.plusHours(1)).estado(EstadoReserva.FINALIZADA).build();
        when(deporteRepo.findById("x1")).thenReturn(Optional.of(deporte));
        when(deporteRepo.findByIdReserva("p1")).thenReturn(List.of(deporte));
        when(deporteRepo.findByDocUsuario(DOC_ANA)).thenReturn(List.of(deporte));
        when(deporteRepo.findByEstadoNotAndFechaFinReservaAfter(any(), any())).thenReturn(List.of(deporte));

        ReservaHotel hotel = ReservaHotel.builder().idHotelReserva("x1").idReserva("p1").docUsuario(DOC_ANA)
                .idHabitacion("h1").motivoCancelacion(SECRETO)
                .fechaCheckIn(manana).fechaCheckOut(manana.plusDays(1)).estado(EstadoReserva.FINALIZADA).build();
        when(hotelRepo.findById("x1")).thenReturn(Optional.of(hotel));
        when(hotelRepo.findByIdReserva("p1")).thenReturn(List.of(hotel));
        when(hotelRepo.findByDocUsuario(DOC_ANA)).thenReturn(List.of(hotel));
        when(hotelRepo.findByIdHabitacionAndEstadoNot(anyString(), any())).thenReturn(List.of(hotel));

        Notificacion aviso = Notificacion.builder().id("x1").docUsuario(DOC_ANA).mensaje(SECRETO).build();
        when(notificacionRepo.findById("x1")).thenReturn(Optional.of(aviso));
        when(notificacionRepo.findByDocUsuarioOrderByFechaDesc(any(), any())).thenReturn(List.of());
        when(notificacionRepo.findByDocUsuarioOrderByFechaDesc(org.mockito.ArgumentMatchers.eq(DOC_ANA), any()))
                .thenReturn(List.of(aviso));

        Mensaje mensaje = Mensaje.builder().id("x1").nombre("Ana").correo(CORREO_ANA).contenido(SECRETO).build();
        when(mensajeRepo.findById("x1")).thenReturn(Optional.of(mensaje));
        when(mensajeRepo.findByCorreoOrderByFechaEnvioDesc(any(), any())).thenReturn(new PageImpl<>(List.of()));
        when(mensajeRepo.findByCorreoOrderByFechaEnvioDesc(org.mockito.ArgumentMatchers.eq(CORREO_ANA), any()))
                .thenReturn(new PageImpl<>(List.of(mensaje)));
        when(mensajeRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        when(cargoRepo.findByDocUsuarioOrderByFechaDesc(DOC_ANA)).thenReturn(List.of(
                Cargo.builder().id("x1").docUsuario(DOC_ANA).concepto(SECRETO).estado(EstadoCargo.PENDIENTE).build()));

        Calificacion opinion = Calificacion.builder().id("x1").categoria(TipoReserva.HOTEL).idReserva("x1").idRecurso("h1")
                .docUsuario(DOC_ANA).nombreCliente("Ana P.").puntuacion(5).comentario("Muy bien").build();
        when(calificacionRepo.findByDocUsuario(DOC_ANA)).thenReturn(List.of(opinion));
        when(calificacionRepo.findByCategoriaAndIdRecursoOrderByFechaDesc(any(), any(), any())).thenReturn(List.of(opinion));

        clearInvocations(authRepo, usuarioRepo, deporteRepo, hotelRepo, notificacionRepo, mensajeRepo, calificacionRepo);
    }

    private void cliente(String usuario, String documento, String correo) {
        when(authRepo.findByUser(usuario)).thenReturn(Optional.of(
                new UsuarioAuth("id-" + usuario, usuario, "hash", List.of(Rol.ROL_CLIENTE))));
        Usuario perfil = Usuario.builder().id("id-" + usuario).nomUsr(usuario).apellUsr("Paz").correo(correo)
                .docId(new Documento("CC", documento)).estado(EstadoUsuario.ACTIVO).verificado(true).build();
        when(usuarioRepo.findById("id-" + usuario)).thenReturn(Optional.of(perfil));
        when(usuarioRepo.findByDocNum(documento)).thenReturn(Optional.of(perfil));
    }

    private MockHttpServletResponse pedir(String usuario, String metodo, String ruta, String cuerpo) throws Exception {
        var peticion = MockMvcRequestBuilders.request(HttpMethod.valueOf(metodo), ruta);
        if (usuario != null) {
            peticion.header("Authorization", "Bearer "
                    + jwt.generarToken(usuario, List.of("ROL_CLIENTE"), usuario, "Paz", "id-" + usuario));
        }
        if (cuerpo != null) peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo.replace('\'', '"'));
        return mvc.perform(peticion).andReturn().getResponse();
    }

    /** Cambia {id}, {documento}... por algo de Ana. */
    private static String conDatosDeAna(String ruta) {
        return ruta.replace("{idReserva}", "p1").replace("{idHabitacion}", "h1")
                .replaceAll("\\{(documento|docNum)}", DOC_ANA).replaceAll("\\{\\w+}", "x1");
    }

    // ── Que no se quede ningún endpoint por fuera ───────────────────────────

    @Test
    void todosLosEndpointsDicenQuienLosPuedeUsar() {
        var clasificados = Stream.of(PUBLICOS, CATALOGO, ANONIMOS, LO_MIO, LO_MIO_SIN_LISTA, CREAR, CON_DUENO, PERSONAL)
                .flatMap(List::stream).collect(Collectors.toCollection(TreeSet::new));
        var reales = rutas.getHandlerMethods().entrySet().stream()
                .filter(e -> e.getValue().getBeanType().getName().startsWith("com.sena.goldenbooking"))
                .flatMap(e -> e.getKey().getMethodsCondition().getMethods().stream()
                        .flatMap(m -> e.getKey().getPatternValues().stream().map(p -> m + " " + p)))
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(reales).as("Endpoint nuevo: agrégalo a la lista que le corresponde en esta prueba")
                .isEqualTo(clasificados);
    }

    // ── Lo que un cliente no puede abrir ────────────────────────────────────

    static List<String> personal() {
        return PERSONAL;
    }

    @ParameterizedTest
    @MethodSource("personal")
    void loDelPersonalLeRespondeNoAUnCliente(String endpoint) throws Exception {
        String[] partes = endpoint.split(" ");
        assertThat(pedir("beto", partes[0], conDatosDeAna(partes[1]), null).getStatus()).isEqualTo(403);
    }

    static List<String> todoLoQuePideSesion() {
        return Stream.of(CATALOGO, ANONIMOS, LO_MIO, LO_MIO_SIN_LISTA, CREAR, CON_DUENO, PERSONAL).flatMap(List::stream).toList();
    }

    @ParameterizedTest
    @MethodSource("todoLoQuePideSesion")
    void sinSesionNoSeEntra(String endpoint) throws Exception {
        String[] partes = endpoint.split(" ");
        assertThat(pedir(null, partes[0], conDatosDeAna(partes[1]), null).getStatus()).isEqualTo(401);
    }

    // ── Lo que tiene dueño ──────────────────────────────────────────────────

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "GET   /api/reservas/deporte/{id}             |",
            "PUT   /api/reservas/deporte/{id}             | {'docUsuario':'2220002220','fInicioReserva':'2030-01-01T10:00:00','fFinReserva':'2030-01-01T11:00:00'}",
            "PATCH /api/reservas/deporte/{id}/cancelar    | {'motivo':'porque sí'}",
            "PATCH /api/reservas/deporte/{id}/reprogramar | {'inicio':'2030-01-01T10:00:00','fin':'2030-01-01T11:00:00'}",
            "PATCH /api/reservas/deporte/{id}/miembros    | {'miembros':[]}",
            "GET   /api/reservas/hotel/{id}               |",
            "PUT   /api/reservas/hotel/{id}               | {'docUsuario':'2220002220','idHabitacion':'h1','fCheckIn':'2030-01-01T15:00:00','fCheckOut':'2030-01-02T12:00:00'}",
            "PATCH /api/reservas/hotel/{id}/cancelar      | {'motivo':'porque sí'}",
            "PATCH /api/reservas/hotel/{id}/reprogramar   | {'inicio':'2030-01-01T10:00:00','fin':'2030-01-03T11:00:00'}",
            "PATCH /api/reservas/hotel/{id}/miembros      | {'miembros':[]}",
            "GET   /api/usuarios/perfil/{id}              |",
            "PATCH /api/usuarios/perfil/{id}              | {'correo':'beto2@correo.com'}",
            "PATCH /api/notificaciones/{id}/leida         |",
            "PATCH /api/contacto/{id}/respuesta-vista     |",
            "POST  /api/calificaciones                    | {'categoria':'HOTEL','idReserva':'x1','puntuacion':1}"
    })
    void conElIdDeOtroClienteNoSePuede(String endpoint, String cuerpo) throws Exception {
        String[] partes = endpoint.split(" +");
        assertThat(CON_DUENO).contains(partes[0] + " " + partes[1]);
        String ruta = partes[1].contains("/perfil/") ? "/api/usuarios/perfil/id-ana" : conDatosDeAna(partes[1]);

        MockHttpServletResponse paraBeto = pedir("beto", partes[0], ruta, cuerpo);

        assertThat(paraBeto.getStatus()).isEqualTo(403);
        sinDatosDeAna(paraBeto);
        verify(deporteRepo, never()).save(any());
        verify(hotelRepo, never()).save(any());
        verify(usuarioRepo, never()).save(any());
        verify(notificacionRepo, never()).save(any());
        verify(mensajeRepo, never()).save(any());
        verify(calificacionRepo, never()).save(any());

        // La misma petición de la dueña no se rechaza por permisos: el 403 de Beto es por no ser suya
        assertThat(pedir("ana", partes[0], ruta, cuerpo).getStatus()).isNotIn(401, 403);
    }

    @Test
    void laListaDeArribaCubreTodoLoQueTieneDueno() throws Exception {
        long casos = getClass().getDeclaredMethod("conElIdDeOtroClienteNoSePuede", String.class, String.class)
                .getAnnotation(CsvSource.class).value().length;
        assertThat(casos).isEqualTo(CON_DUENO.size());
    }

    // ── Listas ──────────────────────────────────────────────────────────────

    static List<String> loMio() {
        return LO_MIO;
    }

    @ParameterizedTest
    @MethodSource("loMio")
    void cadaQuienVeSoloLoSuyo(String endpoint) throws Exception {
        String ruta = conDatosDeAna(endpoint.split(" ")[1]);

        MockHttpServletResponse paraAna = pedir("ana", "GET", ruta, null);
        MockHttpServletResponse paraBeto = pedir("beto", "GET", ruta, null);

        assertThat(paraAna.getContentAsString()).contains("\"x1\""); // hay algo que podría filtrarse
        assertThat(paraBeto.getStatus()).isEqualTo(200);
        assertThat(paraBeto.getContentAsString()).doesNotContain("\"x1\"");
        sinDatosDeAna(paraBeto);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/reservas/deporte/ocupadas",
            "/api/reservas/hotel/habitacion/h1/ocupadas",
            "/api/calificaciones?categoria=HOTEL&idRecurso=h1"
    })
    void loQueSaleDeDatosAjenosNoDiceDeQuienEs(String ruta) throws Exception {
        MockHttpServletResponse paraBeto = pedir("beto", "GET", ruta, null);

        assertThat(paraBeto.getStatus()).isEqualTo(200);
        assertThat(paraBeto.getContentAsString()).isNotEqualTo("[]");
        sinDatosDeAna(paraBeto);
    }

    private static void sinDatosDeAna(MockHttpServletResponse respuesta) throws Exception {
        assertThat(respuesta.getContentAsString()).doesNotContain(DOC_ANA, CORREO_ANA, SECRETO);
    }

    // ── Hacerse pasar por otro al crear ─────────────────────────────────────

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "/api/reservas/deporte | {'docUsuario':'1110001110','espacioId':'e1','fInicioReserva':'2030-01-01T10:00:00','fFinReserva':'2030-01-01T11:00:00'}",
            "/api/reservas/hotel   | {'docUsuario':'1110001110','idHabitacion':'h1','fCheckIn':'2030-01-01T15:00:00','fCheckOut':'2030-01-02T12:00:00'}"
    })
    void noSePuedeReservarANombreDeOtro(String ruta, String cuerpo) throws Exception {
        pedir("beto", "POST", ruta, cuerpo);

        verify(usuarioRepo).findByDocNum(DOC_BETO); // el titular que se valida es quien tiene la sesión
        verify(usuarioRepo, never()).findByDocNum(DOC_ANA);
    }

    @Test
    void noSePuedeEscribirUnMensajeANombreDeOtro() throws Exception {
        pedir("beto", "POST", "/api/contacto",
                "{'nombre':'Ana','correo':'" + CORREO_ANA + "','contenido':'Hola, soy Ana'}");

        ArgumentCaptor<Mensaje> guardado = ArgumentCaptor.forClass(Mensaje.class);
        verify(mensajeRepo).save(guardado.capture());
        assertThat(guardado.getValue().getCorreo()).isEqualTo(CORREO_BETO);
    }

    @Test
    void elPerfilPropioNoPermiteSubirseElRolNiCambiarElDocumento() throws Exception {
        when(usuarioRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        pedir("beto", "PATCH", "/api/usuarios/perfil/id-beto",
                "{'nombre':'Beto','roles':'ROL_ADMIN','documento':'" + DOC_ANA + "','estado':'INACTIVO','verificado':'false'}");

        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepo).save(guardado.capture());
        assertThat(guardado.getValue().getDocId().getNumeroD()).isEqualTo(DOC_BETO);
        assertThat(guardado.getValue().getEstado()).isEqualTo(EstadoUsuario.ACTIVO);
        verify(authRepo, never()).save(any());
    }
}
