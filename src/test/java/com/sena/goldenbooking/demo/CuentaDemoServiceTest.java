package com.sena.goldenbooking.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.sena.goldenbooking.compartido.exception.ConflictoDeNegocioException;
import com.sena.goldenbooking.compartido.exception.RecursoNoEncontradoException;
import com.sena.goldenbooking.reservasdeportivas.model.ReservaDeporte;
import com.sena.goldenbooking.reservashoteleras.model.ReservaHotel;
import com.sena.goldenbooking.usuarios.model.EstadoUsuario;
import com.sena.goldenbooking.usuarios.model.Rol;
import com.sena.goldenbooking.usuarios.model.Usuario;
import com.sena.goldenbooking.usuarios.model.UsuarioAuth;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;
import com.sena.goldenbooking.usuarios.repository.UsuarioRepository;

class CuentaDemoServiceTest {

    private UsuarioRepository usuarioRepo;
    private UsuarioAuthRepository authRepo;
    private MongoTemplate mongo;
    private CuentaDemoService servicio;

    @BeforeEach
    void setUp() {
        usuarioRepo = mock(UsuarioRepository.class);
        authRepo = mock(UsuarioAuthRepository.class);
        mongo = mock(MongoTemplate.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(any())).thenReturn("hash");
        servicio = new CuentaDemoService(usuarioRepo, authRepo, encoder, mongo);
    }

    private void cuentaExistente(EstadoUsuario estado, String idCredenciales, Rol... roles) {
        when(usuarioRepo.findByDocNum(CuentaDemoService.DOCUMENTO))
                .thenReturn(Optional.of(Usuario.builder().id("d1").estado(estado).build()));
        when(authRepo.findByUser(CuentaDemoService.USUARIO)).thenReturn(Optional.of(
                new UsuarioAuth(idCredenciales, CuentaDemoService.USUARIO, "hash", List.of(roles))));
        when(authRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void laPrimeraVezCreaUnClienteVerificado() {
        when(usuarioRepo.findByDocNum(any())).thenReturn(Optional.empty());
        when(authRepo.findByUser(any())).thenReturn(Optional.empty());
        when(usuarioRepo.save(any())).thenAnswer(i -> {
            Usuario u = i.getArgument(0);
            assertEquals(true, u.isVerificado());
            assertNotNull(u.getCorreo());
            u.setId("d1");
            return u;
        });
        when(authRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        UsuarioAuth auth = servicio.obtener();

        assertEquals("d1", auth.getId());
        assertEquals(List.of(Rol.ROL_CLIENTE), auth.getRls());
    }

    @Test
    void siYaExisteNoLaVuelveACrear() {
        cuentaExistente(EstadoUsuario.ACTIVO, "d1", Rol.ROL_CLIENTE);

        assertEquals("d1", servicio.obtener().getId());

        verify(usuarioRepo, never()).save(any());
        verify(authRepo, never()).save(any());
    }

    @Test
    void nuncaEntraComoAdministradorAunqueLeCambienElRol() {
        cuentaExistente(EstadoUsuario.ACTIVO, "d1", Rol.ROL_ADMIN);

        assertEquals(List.of(Rol.ROL_CLIENTE), servicio.obtener().getRls());
    }

    @Test
    void noEntraALaCuentaDeOtraPersonaConElMismoNombreDeUsuario() {
        cuentaExistente(EstadoUsuario.ACTIVO, "otra-persona", Rol.ROL_CLIENTE);

        assertThrows(RecursoNoEncontradoException.class, servicio::obtener);
    }

    @Test
    void apagadaODesactivadaNoDejaEntrar() {
        cuentaExistente(EstadoUsuario.INACTIVO, "d1", Rol.ROL_CLIENTE);
        assertThrows(RecursoNoEncontradoException.class, servicio::obtener);

        cuentaExistente(EstadoUsuario.ACTIVO, "d1", Rol.ROL_CLIENTE);
        ReflectionTestUtils.setField(servicio, "activa", false);
        assertThrows(RecursoNoEncontradoException.class, servicio::obtener);
    }

    @Test
    void limitaLasReservasActivasSumandoDeporteYHotel() {
        when(mongo.count(any(Query.class), eq(ReservaDeporte.class))).thenReturn(2L);
        when(mongo.count(any(Query.class), eq(ReservaHotel.class))).thenReturn(2L);
        servicio.validarCupoDeReservas(); // 4: todavía cabe una

        when(mongo.count(any(Query.class), eq(ReservaHotel.class))).thenReturn(3L);
        assertThrows(ConflictoDeNegocioException.class, servicio::validarCupoDeReservas);
    }
}
