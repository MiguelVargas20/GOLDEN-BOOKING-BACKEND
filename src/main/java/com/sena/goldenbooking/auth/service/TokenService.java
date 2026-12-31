package com.sena.goldenbooking.auth.service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.sena.goldenbooking.auth.model.TipoToken;
import com.sena.goldenbooking.auth.model.TokenVerificacion;
import com.sena.goldenbooking.auth.repository.TokenVerificacionRepository;
import com.sena.goldenbooking.compartido.exception.RecursoNoEncontradoException;
import com.sena.goldenbooking.compartido.exception.SolicitudInvalidaException;
import com.sena.goldenbooking.security.Huella;

@Service
public class TokenService {

    private final TokenVerificacionRepository tokenRepository;

    public TokenService(TokenVerificacionRepository tokenRepository) {
        this.tokenRepository = tokenRepository;
    }

    /**
     * Genera un token nuevo para el correo dado, eliminando primero
     * cualquier token anterior del mismo tipo para evitar duplicados.
     */
    public String generarToken(String correo, TipoToken tipo) {
        tokenRepository.deleteByCorreoAndTipo(correo, tipo);

        String codigo = UUID.randomUUID().toString();

        TokenVerificacion nuevoToken = TokenVerificacion.builder()
                .token(Huella.de(codigo))
                .correo(correo)
                .tipo(tipo)
                .fechaCreacion(LocalDateTime.now())
                .build();

        tokenRepository.save(nuevoToken);
        return codigo;
    }

    /**
     * Valida que el token exista y corresponda al tipo esperado.
     * Devuelve el correo asociado si es válido.
     * Lanza excepción si no existe (inválido o ya expiró y MongoDB lo borró).
     */
    public String validarYObtenerCorreo(String token, TipoToken tipoEsperado) {
        TokenVerificacion tokenEncontrado = buscar(token)
                .orElseThrow(() -> new RecursoNoEncontradoException("El enlace no es válido o ya expiró."));

        if (tokenEncontrado.getTipo() != tipoEsperado) {
            throw new SolicitudInvalidaException("Este enlace no corresponde a esta acción.");
        }

        return tokenEncontrado.getCorreo();
    }

    /** Elimina el token una vez usado, para que no se pueda reutilizar. */
    public void invalidarToken(String token) {
        buscar(token).ifPresent(tokenRepository::delete);
    }

    private Optional<TokenVerificacion> buscar(String token) {
        return token == null ? Optional.empty() : tokenRepository.findByToken(Huella.de(token));
    }
}
