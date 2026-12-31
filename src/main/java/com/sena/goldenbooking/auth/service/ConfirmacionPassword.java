package com.sena.goldenbooking.auth.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.sena.goldenbooking.compartido.exception.SolicitudInvalidaException;
import com.sena.goldenbooking.usuarios.repository.UsuarioAuthRepository;

/** Pide otra vez la contraseña antes de algo delicado: una sesión abierta no basta. */
@Service
public class ConfirmacionPassword {

    private final UsuarioAuthRepository authRepo;
    private final PasswordEncoder encoder;
    private final RateLimitService limites;

    public ConfirmacionPassword(UsuarioAuthRepository authRepo, PasswordEncoder encoder, RateLimitService limites) {
        this.authRepo = authRepo;
        this.encoder = encoder;
        this.limites = limites;
    }

    /**
     * Lanza un error 400 si la contraseña no es la de 'username'. No es un 401: la web lo
     * tomaría como sesión vencida. Los fallos cuentan para el mismo límite del login; si no,
     * con una sesión robada se podría adivinar la contraseña aquí.
     */
    public void exigir(String username, String password, String mensajeSiFalta) {
        if (password == null || password.isBlank()) throw new SolicitudInvalidaException(mensajeSiFalta);

        String clave = RateLimitService.claveLogin(username);
        limites.verificarNoBloqueado(clave, RateLimitService.MAX_INTENTOS_LOGIN);
        boolean correcta = authRepo.findByUser(username)
                .filter(auth -> encoder.matches(password, auth.getPwd())).isPresent();
        if (!correcta) {
            limites.registrarIntento(clave, RateLimitService.VENTANA_LOGIN_MINUTOS);
            throw new SolicitudInvalidaException("La contraseña no es correcta.");
        }
        limites.limpiar(clave);
    }
}
