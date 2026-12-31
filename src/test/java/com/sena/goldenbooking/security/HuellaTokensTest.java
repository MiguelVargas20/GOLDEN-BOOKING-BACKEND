package com.sena.goldenbooking.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.sena.goldenbooking.auth.model.TipoToken;
import com.sena.goldenbooking.auth.model.TokenInvalidado;
import com.sena.goldenbooking.auth.model.TokenVerificacion;
import com.sena.goldenbooking.auth.repository.TokenInvalidadoRepository;
import com.sena.goldenbooking.auth.repository.TokenVerificacionRepository;
import com.sena.goldenbooking.auth.service.AuthServiceImpl;
import com.sena.goldenbooking.auth.service.TokenService;
import com.sena.goldenbooking.compartido.exception.RecursoNoEncontradoException;

/** Quien lea la base no debe encontrar ningún token que pueda usar. */
class HuellaTokensTest {

    private final Map<String, TokenVerificacion> guardados = new HashMap<>();
    private TokenService tokens;

    @BeforeEach
    void setUp() {
        TokenVerificacionRepository repo = mock(TokenVerificacionRepository.class);
        when(repo.save(any())).thenAnswer(i -> {
            TokenVerificacion t = i.getArgument(0);
            guardados.put(t.getToken(), t);
            return t;
        });
        when(repo.findByToken(anyString())).thenAnswer(i -> Optional.ofNullable(guardados.get(i.<String>getArgument(0))));
        tokens = new TokenService(repo);
    }

    @Test
    void elEnlaceDelCorreoSirvePeroLoGuardadoEnLaBaseNo() {
        String enlace = tokens.generarToken("ana@correo.com", TipoToken.RECUPERACION_PASSWORD);
        String enLaBase = guardados.keySet().iterator().next();

        assertThat(enLaBase).isNotEqualTo(enlace).hasSize(64);
        assertThat(tokens.validarYObtenerCorreo(enlace, TipoToken.RECUPERACION_PASSWORD)).isEqualTo("ana@correo.com");
        assertThrows(RecursoNoEncontradoException.class,
                () -> tokens.validarYObtenerCorreo(enLaBase, TipoToken.RECUPERACION_PASSWORD));
    }

    @Test
    void unEnlaceSinTokenSeRechaza() {
        assertThrows(RecursoNoEncontradoException.class,
                () -> tokens.validarYObtenerCorreo(null, TipoToken.RECUPERACION_PASSWORD));
    }

    @Test
    void alCerrarSesionSeGuardaLaHuellaDelToken() {
        JwtService jwt = mock(JwtService.class);
        when(jwt.extraerExpiracion("token-de-ana")).thenReturn(new Date());
        TokenInvalidadoRepository repo = mock(TokenInvalidadoRepository.class);

        new AuthServiceImpl(jwt, repo).logout("token-de-ana");

        ArgumentCaptor<TokenInvalidado> guardado = ArgumentCaptor.forClass(TokenInvalidado.class);
        verify(repo).save(guardado.capture());
        assertThat(guardado.getValue().getHuella()).isEqualTo(Huella.de("token-de-ana")).doesNotContain("token-de-ana");
    }
}
