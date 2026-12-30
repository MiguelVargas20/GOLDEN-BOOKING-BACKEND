package com.sena.goldenbooking.security;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.sena.goldenbooking.compartido.exception.RespuestaError;

@Configuration
public class SecurityConfig {

    private static final String ADMIN = "ROL_ADMIN";
    /** Quienes atienden el club: gestionan reservas, consumos, mensajes y calendario. */
    private static final String[] PERSONAL = {ADMIN, "ROL_RECEPCION"};
    private static final String[] TODOS = {ADMIN, "ROL_RECEPCION", "ROL_CLIENTE"};

    // Inyectamos el filtro de JWT para que se pueda usar en la configuración de seguridad
    private final JwtFilter jwtFilter;

    // Orígenes permitidos por CORS — configurable vía app.cors.allowed-origins
    // (application.properties / variable de entorno CORS_ALLOWED_ORIGINS),
    // así en producción no hay que tocar código para apuntar al dominio real.
    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    public SecurityConfig(JwtFilter jwtFilter) {
        this.jwtFilter = jwtFilter;
    }

    // Configura el AuthenticationManager para manejar la autenticación
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    // Configura la cadena de filtros de seguridad, definiendo las reglas de acceso a las rutas

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> {})
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // ── Públicas ─────────────────────────────────────────
                    .requestMatchers(
                        "/auth/login",
                        "/auth/demo",                    // cuenta de demostración, sin contraseña
                        // Público: debe poder cerrarse sesión aunque el access token
                        // ya haya expirado (si no, el refresh token nunca se revocaba).
                        // AuthController.logout valida el token por su cuenta.
                        "/auth/logout",
                        "/auth/refresh",
                        "/auth/recuperar-password",
                        "/auth/verificar-cuenta",        // ← nuevo
                        "/auth/solicitar-recuperacion",  // ← nuevo
                        "/auth/restablecer-password",    // ← nuevo
                        "/api/usuarios/registro",
                        "/ws/**",
                        // Salud del servicio (Render y el monitor de disponibilidad)
                        "/actuator/health"
                        
                    ).permitAll()

                    // ── Imagen de un espacio deportivo: pública porque el navegador
                    //    la carga con <img src>, que no envía el token ────────
                    .requestMatchers(HttpMethod.GET, "/api/espacios-deportivos/*/imagen").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/habitaciones/*/imagen").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/habitaciones/*/imagenes/*").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/eventos/*/imagen").permitAll()

                    // ── Documentación Swagger / OpenAPI ───────────────────
                    .requestMatchers(
                        "/swagger-ui.html",
                        "/swagger-ui/**",
                        "/v3/api-docs/**",
                        "/v3/api-docs.yaml"
                    ).permitAll()

                    // ── Perfil propio — VA PRIMERO antes que restricciones de ADMIN ──
                    // Igual que en reservas: esta regla solo exige una sesión.
                    // El chequeo de "es TU perfil" (comparando el id del JWT contra
                    // el {id} de la URL) vive en UsuarioController/validarPropioPerfil,
                    // no aquí.
                    .requestMatchers(HttpMethod.GET,   "/api/usuarios/perfil/**").hasAnyAuthority(TODOS)
                    .requestMatchers(HttpMethod.PATCH, "/api/usuarios/perfil/**").hasAnyAuthority(TODOS)

                    // ── Solo ADMIN — Usuarios ─────────────────────────────
                    // Crear cuentas desde el panel (el registro público es /api/usuarios/registro, arriba).
                    // Antes POST /api/usuarios no tenía regla y caía en "cualquier autenticado".
                    .requestMatchers(HttpMethod.POST,   "/api/usuarios", "/api/usuarios/").hasAuthority(ADMIN)
                    // Recepción busca al cliente por su documento (el service no le muestra cuentas del personal)
                    .requestMatchers(HttpMethod.GET,    "/api/usuarios/doc/*").hasAnyAuthority(PERSONAL)
                    .requestMatchers(HttpMethod.GET,    "/api/usuarios/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.PUT,    "/api/usuarios/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.PATCH,  "/api/usuarios/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.DELETE, "/api/usuarios/**").hasAuthority(ADMIN)

                    // ── Solo ADMIN — Habitaciones ─────────────────────────
                    // FIX: faltaba PATCH en esta lista. Sin esta línea, un PATCH a
                    // /api/habitaciones/{id}/estado caía en el "anyRequest().authenticated()"
                    // de más abajo, que solo exige estar logueado (con cualquier rol) —
                    // así que cualquier CLIENTE podía cambiar el estado de una habitación
                    // (ej. ponerla en MANTENIMIENTO) sin ser admin.
                    .requestMatchers(HttpMethod.POST,   "/api/habitaciones/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.PUT,    "/api/habitaciones/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.PATCH,  "/api/habitaciones/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.DELETE, "/api/habitaciones/**").hasAuthority(ADMIN)

                    // ── Solo ADMIN — Tipos de Habitación ─────────────────
                    .requestMatchers(HttpMethod.POST,   "/api/tipohabitaciones/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.PUT,    "/api/tipohabitaciones/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.DELETE, "/api/tipohabitaciones/**").hasAuthority(ADMIN)

                    // ── Panel del día: el personal (recepción lo recibe sin los ingresos) ──
                    .requestMatchers("/api/dashboard/**").hasAnyAuthority(PERSONAL)
                    .requestMatchers("/api/calendario/**").hasAnyAuthority(PERSONAL)
                    // Reportes (finanzas): solo ADMIN
                    .requestMatchers("/api/reportes/**").hasAuthority(ADMIN)
                    // Eventos: los clientes ven los próximos; crear y editar solo ADMIN
                    .requestMatchers(HttpMethod.GET, "/api/eventos/proximos").hasAnyAuthority(TODOS)
                    .requestMatchers("/api/eventos/**").hasAuthority(ADMIN)
                    // Cargos: el cliente ve los suyos; el personal registra y cobra; borrar un consumo, solo ADMIN
                    .requestMatchers(HttpMethod.GET, "/api/cargos/mios").hasAnyAuthority(TODOS)
                    .requestMatchers(HttpMethod.DELETE, "/api/cargos/**").hasAuthority(ADMIN)
                    .requestMatchers("/api/cargos/**").hasAnyAuthority(PERSONAL)
                    // Membresías: cada usuario ve la suya; el panel de socios es solo ADMIN
                    .requestMatchers(HttpMethod.GET, "/api/membresias/mia").hasAnyAuthority(TODOS)
                    .requestMatchers("/api/membresias/**").hasAuthority(ADMIN)
                    // Notificaciones y calificaciones: cada usuario las suyas (el service usa su documento)
                    .requestMatchers("/api/notificaciones/**").hasAnyAuthority(TODOS)
                    .requestMatchers(HttpMethod.GET,  "/api/calificaciones/**").hasAnyAuthority(TODOS)
                    .requestMatchers(HttpMethod.POST, "/api/calificaciones").hasAnyAuthority(TODOS)

                    // ── Espacios deportivos: lectura cualquier rol, escritura solo ADMIN ──
                    .requestMatchers(HttpMethod.GET,    "/api/espacios-deportivos/**").hasAnyAuthority(TODOS)
                    .requestMatchers(HttpMethod.POST,   "/api/espacios-deportivos/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.PUT,    "/api/espacios-deportivos/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.PATCH,  "/api/espacios-deportivos/**").hasAuthority(ADMIN)
                    .requestMatchers(HttpMethod.DELETE, "/api/espacios-deportivos/**").hasAuthority(ADMIN)

                    // ── Solo ADMIN — Eliminar reservas ────────────────────
                    .requestMatchers(HttpMethod.DELETE, "/api/reservas/**").hasAuthority(ADMIN)

                    // ── Cualquier rol — Reservas ────────────────────────
                    // OJO al agregar una ruta nueva aquí: esta regla solo exige
                    // estar autenticado — NO valida dueño.
                    // La validación de "solo el dueño o el personal" vive en el
                    // CONTROLLER de cada recurso (ReservaController,
                    // ReservaHotelController, ReservaDeporteController), comparando
                    // el docUsuario del JWT contra el dueño real de la reserva.
                    // Si agregas un endpoint nuevo bajo /api/reservas/** y se te
                    // olvida ese chequeo en el controller, cualquier CLIENTE
                    // autenticado podría ver/editar reservas ajenas (fue justo
                    // el Hallazgo 2 de la auditoría — ver ReservaController).
                    .requestMatchers(HttpMethod.GET,   "/api/reservas/**").hasAnyAuthority(TODOS)
                    .requestMatchers(HttpMethod.POST,  "/api/reservas/**").hasAnyAuthority(TODOS)
                    .requestMatchers(HttpMethod.PATCH, "/api/reservas/**").hasAnyAuthority(TODOS)

                    // ── Cualquier rol — Habitaciones lectura ────────────
                    .requestMatchers(HttpMethod.GET, "/api/habitaciones/**").hasAnyAuthority(TODOS)
                    .requestMatchers(HttpMethod.GET, "/api/tipohabitaciones/**").hasAnyAuthority(TODOS)

                    // ── Cualquier rol — Mensajes de contacto ─────────────
                    .requestMatchers(HttpMethod.POST, "/api/contacto").hasAnyAuthority(TODOS)

                    // ── Cualquier rol — el usuario ve y gestiona SUS PROPIOS mensajes/respuestas
                    // (deben ir ANTES que la regla general de abajo, que restringe todo /api/contacto/** al personal)
                    .requestMatchers(HttpMethod.GET,   "/api/contacto/mios/**").hasAnyAuthority(TODOS)
                    .requestMatchers(HttpMethod.PATCH, "/api/contacto/*/respuesta-vista").hasAnyAuthority(TODOS)

                    // ── Personal — Mensajes de contacto ───────────────────
                    .requestMatchers(HttpMethod.GET,   "/api/contacto/**").hasAnyAuthority(PERSONAL)
                    .requestMatchers(HttpMethod.PATCH, "/api/contacto/**").hasAnyAuthority(PERSONAL)


                    // ── Todo lo demás requiere JWT ────────────────────────
                    .anyRequest().authenticated()
                )
                // Respuestas JSON (mismo formato que GlobalExceptionHandler) cuando
                // falla la autenticación o faltan permisos ANTES de llegar al
                // controller. Antes: 403 sin cuerpo para peticiones sin sesión y
                // 401 sin cuerpo desde el JwtFilter.
                .exceptionHandling(ex -> ex
                    .authenticationEntryPoint((request, response, authException) -> {
                        Object motivo = request.getAttribute(JwtFilter.ATRIBUTO_MOTIVO);
                        String codigo = motivo != null ? motivo.toString() : "NO_AUTENTICADO";
                        String mensaje = switch (codigo) {
                            case JwtFilter.MOTIVO_SESION_EXPIRADA -> "Tu sesión expiró. Inicia sesión de nuevo.";
                            case JwtFilter.MOTIVO_CUENTA_INACTIVA -> "Tu cuenta está inactiva. Contacta al administrador.";
                            case JwtFilter.MOTIVO_TOKEN_INVALIDO -> "Tu sesión no es válida. Inicia sesión de nuevo.";
                            default -> "Debes iniciar sesión para continuar.";
                        };
                        RespuestaError.escribir(response, HttpStatus.UNAUTHORIZED, codigo, mensaje, request.getRequestURI());
                    })
                    .accessDeniedHandler((request, response, accessDeniedException) ->
                        RespuestaError.escribir(response, HttpStatus.FORBIDDEN, "ACCESO_DENEGADO",
                                "No tienes permiso para realizar esta acción.", request.getRequestURI()))
                )
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

            return http.build();
        }
    // Configura CORS para permitir solicitudes desde el frontend.
    // Los orígenes permitidos se leen de app.cors.allowed-origins (variable
    // de entorno CORS_ALLOWED_ORIGINS), separados por coma. Antes este bean
    // ignoraba esa variable y usaba una lista fija — funcionaba en local
    // pero iba a fallar en producción con un dominio distinto.
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        // Patrones: admite orígenes exactos y comodines (previews de Vercel)
        config.setAllowedOriginPatterns(OrigenesPermitidos.parsear(allowedOrigins));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        // Aplica esta configuración a todas las rutas
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}