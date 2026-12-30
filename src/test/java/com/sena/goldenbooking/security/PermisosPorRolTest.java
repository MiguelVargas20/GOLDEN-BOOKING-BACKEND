package com.sena.goldenbooking.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.support.TestPropertySourceUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import com.sena.goldenbooking.auth.repository.TokenInvalidadoRepository;
import com.sena.goldenbooking.usuarios.model.EstadoUsuario;
import com.sena.goldenbooking.usuarios.model.Rol;
import com.sena.goldenbooking.usuarios.model.Usuario;
import com.sena.goldenbooking.usuarios.model.UsuarioAuth;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;
import com.sena.goldenbooking.usuarios.repository.UsuarioRepository;

/**
 * Qué puede abrir cada rol, contra las reglas reales de SecurityConfig y el
 * JwtFilter real. Los controllers se reemplazan por uno que siempre responde 200:
 * lo que se prueba es quién llega hasta ellos.
 */
class PermisosPorRolTest {

    private static AnnotationConfigWebApplicationContext contexto;
    private static MockMvc mvc;

    @BeforeAll
    static void iniciar() {
        contexto = new AnnotationConfigWebApplicationContext();
        contexto.setServletContext(new MockServletContext());
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(contexto, "app.cors.allowed-origins=http://localhost:5173",
                "miclavesecreta=clave-de-pruebas-de-al-menos-32-caracteres!!");
        contexto.register(Configuracion.class);
        contexto.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(contexto)
                .addFilters(contexto.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class)).build();
    }

    @AfterAll
    static void cerrar() {
        contexto.close();
    }

    // método, ruta, ¿admin?, ¿recepción?, ¿cliente?
    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            // Lo que recepción comparte con el administrador
            "GET,    /api/dashboard,                         true, true,  false",
            "GET,    /api/calendario/semana,                 true, true,  false",
            "GET,    /api/usuarios/doc/52123456,             true, true,  false",
            "POST,   /api/cargos,                            true, true,  false",
            "GET,    /api/cargos/pendientes,                 true, true,  false",
            "PATCH,  /api/cargos/cuenta/52123456/pagar,      true, true,  false",
            "GET,    /api/contacto,                          true, true,  false",
            "PATCH,  /api/contacto/m1/responder,             true, true,  false",
            // Solo del administrador
            "GET,    /api/usuarios,                          true, false, false",
            "GET,    /api/usuarios/u1,                       true, false, false",
            "POST,   /api/usuarios,                          true, false, false",
            "PUT,    /api/usuarios/u1,                       true, false, false",
            "DELETE, /api/usuarios/u1,                       true, false, false",
            "GET,    /api/reportes,                          true, false, false",
            "GET,    /api/reportes/excel,                    true, false, false",
            "DELETE, /api/cargos/c1,                         true, false, false",
            "DELETE, /api/reservas/deporte/r1,               true, false, false",
            "GET,    /api/membresias/socios,                 true, false, false",
            "PUT,    /api/membresias/config,                 true, false, false",
            "POST,   /api/eventos,                           true, false, false",
            "POST,   /api/habitaciones,                      true, false, false",
            "PATCH,  /api/habitaciones/h1/estado,            true, false, false",
            "PUT,    /api/tipohabitaciones/t1,               true, false, false",
            "PATCH,  /api/espacios-deportivos/e1/estado,     true, false, false",
            // Para cualquiera con sesión (el dueño se valida en cada controller)
            "GET,    /api/reservas/deporte,                  true, true,  true",
            "PATCH,  /api/reservas/hotel/r1/confirmar,       true, true,  true",
            "GET,    /api/habitaciones,                      true, true,  true",
            "GET,    /api/espacios-deportivos,               true, true,  true",
            "PATCH,  /api/usuarios/perfil/u1,                true, true,  true",
            "GET,    /api/cargos/mios,                       true, true,  true",
            "GET,    /api/contacto/mios,                     true, true,  true"
    })
    void cadaRolEntraSoloALoSuyo(String metodo, String ruta, boolean admin, boolean recepcion, boolean cliente) throws Exception {
        assertEquals(admin ? 200 : 403, estado(metodo, ruta, "ROL_ADMIN"), "administrador");
        assertEquals(recepcion ? 200 : 403, estado(metodo, ruta, "ROL_RECEPCION"), "recepción");
        assertEquals(cliente ? 200 : 403, estado(metodo, ruta, "ROL_CLIENTE"), "cliente");
    }

    @Test
    void sinSesionNoSeEntraAlPanel() throws Exception {
        assertEquals(401, estado("GET", "/api/dashboard", null));
    }

    private static int estado(String metodo, String ruta, String rol) throws Exception {
        var peticion = MockMvcRequestBuilders.request(HttpMethod.valueOf(metodo), ruta);
        if (rol != null) {
            String token = contexto.getBean(JwtService.class).generarToken(rol, List.of(rol), "Ana", "Paz", rol);
            peticion.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(peticion).andReturn().getResponse().getStatus();
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import(SecurityConfig.class)
    static class Configuracion {

        @Bean
        JwtService jwtService() {
            return new JwtService();
        }

        /** Un usuario por rol; el nombre de usuario es el mismo rol. */
        @Bean
        JwtFilter jwtFilter(JwtService jwtService) {
            UsuarioAuthRepository authRepo = mock(UsuarioAuthRepository.class);
            UsuarioRepository usuarioRepo = mock(UsuarioRepository.class);
            for (Rol rol : Rol.values()) {
                UsuarioAuth auth = new UsuarioAuth();
                auth.setId(rol.name());
                auth.setUser(rol.name());
                auth.setRls(List.of(rol));
                when(authRepo.findByUser(rol.name())).thenReturn(Optional.of(auth));
                when(usuarioRepo.findById(rol.name())).thenReturn(Optional.of(
                        Usuario.builder().id(rol.name()).estado(EstadoUsuario.ACTIVO).build()));
            }
            return new JwtFilter(jwtService, mock(TokenInvalidadoRepository.class), authRepo, usuarioRepo);
        }

        @Bean
        ControladorDePrueba controladorDePrueba() {
            return new ControladorDePrueba();
        }
    }

    @RestController
    static class ControladorDePrueba {
        @RequestMapping("/api/**")
        String responder() {
            return "ok";
        }
    }
}
