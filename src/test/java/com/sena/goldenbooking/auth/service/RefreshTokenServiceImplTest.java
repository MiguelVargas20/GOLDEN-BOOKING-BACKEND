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
import java.util.Date;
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
}
