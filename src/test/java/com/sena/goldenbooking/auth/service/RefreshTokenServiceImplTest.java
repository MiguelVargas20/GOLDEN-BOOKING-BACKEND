package com.sena.goldenbooking.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.sena.goldenbooking.auth.model.RefreshToken;
import com.sena.goldenbooking.auth.repository.RefreshTokenRepository;
import com.sena.goldenbooking.compartido.exception.RefreshTokenInvalidoException;

/** Renovar la sesión la alarga 7 días, pero nunca más de 30 desde que se inició. */
class RefreshTokenServiceImplTest {

    private final RefreshTokenRepository repo = mock(RefreshTokenRepository.class);
    private final RefreshTokenServiceImpl service = new RefreshTokenServiceImpl(repo);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "diasExpiracion", 7);
        ReflectionTestUtils.setField(service, "diasMaximos", 30);
    }

    private static Date enDias(long dias) {
        return Date.from(Instant.now().plus(Duration.ofDays(dias)));
    }

    private void guardado(Date inicioSesion, Date creadoEn) {
        when(repo.findByTokenHash(anyString())).thenReturn(Optional.of(RefreshToken.builder()
                .userId("u1").familyId("f1").inicioSesion(inicioSesion).creadoEn(creadoEn).expiracion(enDias(3)).build()));
    }

    @Test
    void enUnaSesionRecienteSeRenuevaPorSieteDias() {
        guardado(enDias(-5), enDias(-1));
        assertThat(service.rotar("token").expiracion()).isCloseTo(enDias(7), 5000);
    }

    @Test
    void cercaDelMaximoSoloSeRenuevaHastaCumplirlo() {
        guardado(enDias(-28), enDias(-1));
        assertThat(service.rotar("token").expiracion()).isCloseTo(enDias(2), 5000);
    }

    @Test
    void alPasarElMaximoHayQueIniciarSesionDeNuevo() {
        guardado(enDias(-31), enDias(-1));
        assertThrows(RefreshTokenInvalidoException.class, () -> service.rotar("token"));
        verify(repo, never()).save(any());
    }

    @Test
    void lasSesionesAnterioresAEsteCambioSiguenFuncionando() {
        guardado(null, enDias(-1));
        assertThat(service.rotar("token").expiracion()).isCloseTo(enDias(7), 5000);
    }

    // ── Margen al renovar: con un repositorio en memoria ─────────

    private final List<RefreshToken> guardados = new ArrayList<>();

    private RefreshTokenServiceImpl conMemoria() {
        when(repo.save(any())).thenAnswer(i -> {
            RefreshToken t = i.getArgument(0);
            if (!guardados.contains(t)) guardados.add(t);
            return t;
        });
        when(repo.findByTokenHash(anyString())).thenAnswer(i -> guardados.stream()
                .filter(t -> t.getTokenHash().equals(i.getArgument(0))).findFirst());
        when(repo.findByFamilyId(anyString())).thenAnswer(i -> List.copyOf(guardados));
        when(repo.findByUserIdAndRevocadoFalse(anyString())).thenAnswer(i -> guardados.stream()
                .filter(t -> !t.isRevocado()).toList());
        when(repo.existsByFamilyIdAndRevocadoFalse(anyString())).thenAnswer(i -> guardados.stream()
                .anyMatch(t -> !t.isRevocado()));
        return service;
    }

    @Test
    void recargarMientrasSeRenuevaNoCierraLaSesion() {
        String primero = conMemoria().crearNuevoRefreshToken("u1", true).rawToken();
        service.rotar(primero); // esta respuesta nunca llegó al navegador

        String nuevo = service.rotar(primero).rawToken();
        assertThat(service.rotar(nuevo).rawToken()).isNotBlank();
    }

    @Test
    void usarUnTokenViejoPasadoElMargenCierraLaSesion() {
        String primero = conMemoria().crearNuevoRefreshToken("u1", true).rawToken();
        String vigente = service.rotar(primero).rawToken();
        guardados.get(0).setReemplazadoEn(Date.from(Instant.now().minusSeconds(31)));

        assertThrows(RefreshTokenInvalidoException.class, () -> service.rotar(primero));
        assertThrows(RefreshTokenInvalidoException.class, () -> service.rotar(vigente));
    }

    @Test
    void trasCerrarSesionOCambiarLaClaveElMargenNoSirve() {
        String primero = conMemoria().crearNuevoRefreshToken("u1", true).rawToken();
        service.revocarPorToken(service.rotar(primero).rawToken());
        assertThrows(RefreshTokenInvalidoException.class, () -> service.rotar(primero));

        guardados.clear();
        String otro = service.crearNuevoRefreshToken("u1", true).rawToken();
        service.rotar(otro);
        service.revocarTodosDelUsuario("u1");
        assertThrows(RefreshTokenInvalidoException.class, () -> service.rotar(otro));
    }

    @Test
    void alRenovarSeRecuerdaSiMarcoRecordarme() {
        String sinRecordar = conMemoria().crearNuevoRefreshToken("u1", false).rawToken();
        assertThat(service.rotar(sinRecordar).recordar()).isFalse();
    }
}
