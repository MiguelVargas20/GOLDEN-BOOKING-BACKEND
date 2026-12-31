package com.sena.goldenbooking.auth.service;

public interface RefreshTokenService {

    /**
     * Resultado de emitir o rotar un refresh token: el valor crudo
     * (solo existe en memoria/cookie, nunca se persiste así) y su fecha
     * de expiración, junto con el id del usuario dueño y si marcó "Recordarme".
     */
    record RefreshTokenPair(String rawToken, java.util.Date expiracion, String userId, boolean recordar) {}

    /**
     * Crea una nueva familia de refresh tokens (usado en login).
     */
    RefreshTokenPair crearNuevoRefreshToken(String userId, boolean recordar);

    /**
     * Valida el refresh token crudo recibido y, si es válido, lo rota:
     * revoca el actual y emite uno nuevo de la misma familia.
     *
     * Si el token no existe, expiró, o ya estaba revocado (reuso/robo),
     * lanza RefreshTokenInvalidoException y revoca toda la familia. Excepción:
     * un token cambiado hace segundos se acepta otra vez (ver SEGUNDOS_DE_GRACIA).
     */
    RefreshTokenPair rotar(String rawToken);

    /**
     * Cierra la sesión a la que pertenece el token recibido (usado en logout).
     * No lanza error si el token ya no existe.
     */
    void revocarPorToken(String rawToken);

    /**
     * Revoca TODOS los refresh tokens vigentes del usuario (todas sus
     * sesiones/dispositivos). Se usa al cambiar o restablecer la contraseña:
     * si alguien había robado una sesión, deja de poder renovarla.
     */
    void revocarTodosDelUsuario(String userId);
}