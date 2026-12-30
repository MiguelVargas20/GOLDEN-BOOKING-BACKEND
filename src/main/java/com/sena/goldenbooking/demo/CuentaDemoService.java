package com.sena.goldenbooking.demo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.sena.goldenbooking.compartido.config.ZonaHoraria;
import com.sena.goldenbooking.compartido.exception.ConflictoDeNegocioException;
import com.sena.goldenbooking.compartido.exception.RecursoNoEncontradoException;
import com.sena.goldenbooking.notificaciones.model.Notificacion;
import com.sena.goldenbooking.reservas.model.EstadoReserva;
import com.sena.goldenbooking.reservas.model.Reserva;
import com.sena.goldenbooking.reservasdeportivas.model.ReservaDeporte;
import com.sena.goldenbooking.reservashoteleras.model.ReservaHotel;
import com.sena.goldenbooking.usuarios.model.Direccion;
import com.sena.goldenbooking.usuarios.model.Documento;
import com.sena.goldenbooking.usuarios.model.EstadoUsuario;
import com.sena.goldenbooking.usuarios.model.Rol;
import com.sena.goldenbooking.usuarios.model.Usuario;
import com.sena.goldenbooking.usuarios.model.UsuarioAuth;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;
import com.sena.goldenbooking.usuarios.repository.UsuarioRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Cuenta de demostración: deja ver la app como cliente sin registrarse.
 *
 * Se entra por POST /auth/demo, sin contraseña: la cuenta tiene una aleatoria
 * que nadie conoce, así no hay una clave publicada ni forma de cambiarla. Es
 * una cuenta COMPARTIDA por todos los visitantes, por eso:
 *  - siempre es cliente (nunca administrador);
 *  - solo puede reservar y gestionar sus reservas (ver RestriccionCuentaDemo);
 *  - tiene un máximo de reservas activas, para no llenar el calendario;
 *  - lo que crea se borra solo al pasar las horas de app.demo.horas-datos.
 *
 * Se apaga con DEMO_ACTIVA=false.
 */
@Slf4j
@Service
public class CuentaDemoService {

    public static final String USUARIO = "cuenta-demo";
    static final String DOCUMENTO = "DEMO-0001";
    static final int MAXIMO_RESERVAS_ACTIVAS = 5;

    // ".invalid" está reservado (RFC 2606): nunca existirá y EmailService no le envía nada
    private static final String CORREO = "demo@goldenbooking.invalid";
    private static final List<EstadoReserva> ACTIVAS = List.of(EstadoReserva.PENDIENTE, EstadoReserva.CONFIRMADA);

    private final UsuarioRepository usuarioRepo;
    private final UsuarioAuthRepository authRepo;
    private final PasswordEncoder passwordEncoder;
    private final MongoTemplate mongo;

    @Value("${app.demo.activa:true}")
    private boolean activa = true;

    @Value("${app.demo.horas-datos:24}")
    private int horasDatos = 24;

    public CuentaDemoService(UsuarioRepository usuarioRepo, UsuarioAuthRepository authRepo,
                             PasswordEncoder passwordEncoder, MongoTemplate mongo) {
        this.usuarioRepo = usuarioRepo;
        this.authRepo = authRepo;
        this.passwordEncoder = passwordEncoder;
        this.mongo = mongo;
    }

    public static boolean esDemo(Authentication autenticacion) {
        return autenticacion != null && USUARIO.equals(autenticacion.getName());
    }

    /** Credenciales de la cuenta demo; la crea la primera vez (o si un administrador la eliminó). */
    public UsuarioAuth obtener() {
        if (!activa) {
            throw new RecursoNoEncontradoException("La cuenta de demostración no está disponible.");
        }
        Usuario perfil = usuarioRepo.findByDocNum(DOCUMENTO).orElseGet(this::crearPerfil);
        if (perfil.getEstado() == EstadoUsuario.INACTIVO) {
            throw new RecursoNoEncontradoException("La cuenta de demostración no está disponible.");
        }

        UsuarioAuth auth = authRepo.findByUser(USUARIO).orElseGet(() -> crearCredenciales(perfil.getId()));
        // Si una persona se registró antes con ese nombre de usuario, no se entra a SU cuenta
        if (!perfil.getId().equals(auth.getId())) {
            log.error("El usuario '{}' pertenece a otra cuenta: la demo no puede usarse.", USUARIO);
            throw new RecursoNoEncontradoException("La cuenta de demostración no está disponible.");
        }
        // Es una cuenta pública: aunque alguien le cambie el rol, sigue siendo solo cliente
        if (!List.of(Rol.ROL_CLIENTE).equals(auth.getRls())) {
            auth.setRls(List.of(Rol.ROL_CLIENTE));
            auth = authRepo.save(auth);
        }
        return auth;
    }

    private Usuario crearPerfil() {
        Usuario nuevo = Usuario.builder()
                .nomUsr("Visitante")
                .apellUsr("Demo")
                .docId(new Documento("CC", DOCUMENTO))
                .tel("3000000000")
                .correo(CORREO)
                .dir(new Direccion(null, null, "Bogotá", "Colombia"))
                .fNac(LocalDate.of(1995, 1, 1))
                .estado(EstadoUsuario.ACTIVO)
                .fReg(LocalDateTime.now())
                .verificado(true)
                .build();
        try {
            log.info("Creando la cuenta de demostración.");
            return usuarioRepo.save(nuevo);
        } catch (DuplicateKeyException e) {
            // Dos visitantes entraron a la vez por primera vez: vale la que ya se creó
            return usuarioRepo.findByDocNum(DOCUMENTO).orElseThrow(() -> e);
        }
    }

    private UsuarioAuth crearCredenciales(String idPerfil) {
        String claveQueNadieConoce = passwordEncoder.encode(UUID.randomUUID().toString());
        return authRepo.save(new UsuarioAuth(idPerfil, USUARIO, claveQueNadieConoce, List.of(Rol.ROL_CLIENTE)));
    }

    /** Impide que los visitantes llenen el calendario con reservas de prueba. */
    public void validarCupoDeReservas() {
        Query activas = Query.query(Criteria.where("docUsuario").is(DOCUMENTO).and("estado").in(ACTIVAS));
        long total = mongo.count(activas, ReservaDeporte.class) + mongo.count(activas, ReservaHotel.class);
        if (total >= MAXIMO_RESERVAS_ACTIVAS) {
            throw new ConflictoDeNegocioException("La cuenta de demostración ya tiene " + total
                    + " reservas activas. Cancela una para probar otra.");
        }
    }

    /** Cada hora borra lo que los visitantes dejaron hace más de app.demo.horas-datos. */
    @Scheduled(initialDelay = 120_000, fixedDelay = 3_600_000)
    public void limpiarDatosAntiguos() {
        LocalDateTime limite = ZonaHoraria.ahora().minusHours(horasDatos);
        Query antiguas = Query.query(Criteria.where("docUsuario").is(DOCUMENTO).and("fechaSolicitud").lt(limite));

        List<String> padres = new ArrayList<>();
        mongo.findAllAndRemove(antiguas, ReservaDeporte.class).forEach(r -> padres.add(r.getIdReserva()));
        mongo.findAllAndRemove(antiguas, ReservaHotel.class).forEach(r -> padres.add(r.getIdReserva()));
        if (!padres.isEmpty()) {
            mongo.remove(Query.query(Criteria.where("_id").in(padres).and("documentoUsuario").is(DOCUMENTO)), Reserva.class);
            log.info("Cuenta demo: {} reservas de prueba eliminadas.", padres.size());
        }
        mongo.remove(Query.query(Criteria.where("docUsuario").is(DOCUMENTO).and("fecha").lt(limite)), Notificacion.class);
    }
}
