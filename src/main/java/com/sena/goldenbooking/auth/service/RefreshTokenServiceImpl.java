package com.sena.goldenbooking.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.sena.goldenbooking.auth.model.RefreshToken;
import com.sena.goldenbooking.auth.repository.RefreshTokenRepository;
import com.sena.goldenbooking.compartido.exception.RefreshTokenInvalidoException;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class RefreshTokenServiceImpl implements RefreshTokenService {

    private final RefreshTokenRepository repo;
    private final SecureRandom random = new SecureRandom();

    // Días de validez del refresh token (configurable por properties/env)
    @Value("${jwt.refresh.expiracion-dias:7}")
    private int diasExpiracion;

    // Máximo de días de una sesión contando desde el login. Cada renovación da otros
    // 'diasExpiracion', así que sin este tope una sesión (o un token robado) no terminaba nunca.
    @Value("${jwt.refresh.maximo-dias:30}")
    private int diasMaximos;

    public RefreshTokenServiceImpl(RefreshTokenRepository repo) {
        this.repo = repo;
    }

    @Override
    public RefreshTokenPair crearNuevoRefreshToken(String userId) {
        String familyId = UUID.randomUUID().toString();
        return emitirNuevoToken(userId, familyId, new Date());
    }

    @Override
    public RefreshTokenPair rotar(String rawToken) {
        String hash = hashear(rawToken);

        RefreshToken actual = repo.findByTokenHash(hash)
                .orElseThrow(() -> new RefreshTokenInvalidoException("Refresh token inválido o desconocido"));

        if (actual.isRevocado()) {
            // El token ya fue usado antes (o cerrado sesión): esto es reuso.
            // Se asume posible robo → se revoca toda la sesión/familia.
            log.warn("Reuso de refresh token detectado. userId={} familyId={} — revocando toda la familia",
                    actual.getUserId(), actual.getFamilyId());
            revocarFamilia(actual.getFamilyId());
            throw new RefreshTokenInvalidoException(
                    "Refresh token ya utilizado. Por seguridad se cerraron todas las sesiones, vuelve a iniciar sesión.");
        }

        if (actual.getExpiracion().before(new Date())) {
            throw new RefreshTokenInvalidoException("Refresh token expirado, vuelve a iniciar sesión");
        }

        if (finDeSesion(inicioDe(actual)).before(new Date())) {
            throw new RefreshTokenInvalidoException("Tu sesión llegó a su duración máxima, vuelve a iniciar sesión");
        }

        // Rotación: se consume el actual y se emite uno nuevo de la misma familia
        actual.setRevocado(true);
        actual.setRevocadoEn(new Date());
        repo.save(actual);

        return emitirNuevoToken(actual.getUserId(), actual.getFamilyId(), inicioDe(actual));
    }

    @Override
    public void revocarPorToken(String rawToken) {
        String hash = hashear(rawToken);
        repo.findByTokenHash(hash).ifPresent(t -> {
            t.setRevocado(true);
            t.setRevocadoEn(new Date());
            repo.save(t);
        });
    }

    @Override
    public void revocarTodosDelUsuario(String userId) {
        List<RefreshToken> vigentes = repo.findByUserIdAndRevocadoFalse(userId);
        Date ahora = new Date();
        vigentes.forEach(t -> {
            t.setRevocado(true);
            t.setRevocadoEn(ahora);
        });
        repo.saveAll(vigentes);
        log.info("Revocados {} refresh tokens del usuario {}", vigentes.size(), userId);
    }

    private void revocarFamilia(String familyId) {
        List<RefreshToken> familia = repo.findByFamilyId(familyId);
        Date ahora = new Date();
        familia.forEach(t -> {
            t.setRevocado(true);
            t.setRevocadoEn(ahora);
        });
        repo.saveAll(familia);
    }

    /** Los tokens guardados antes de existir 'inicioSesion' cuentan desde que se crearon. */
    private static Date inicioDe(RefreshToken token) {
        if (token.getInicioSesion() != null) return token.getInicioSesion();
        return token.getCreadoEn() != null ? token.getCreadoEn() : new Date();
    }

    private Date finDeSesion(Date inicio) {
        return new Date(inicio.getTime() + Duration.ofDays(diasMaximos).toMillis());
    }

    private RefreshTokenPair emitirNuevoToken(String userId, String familyId, Date inicioSesion) {
        String raw = generarTokenCrudo();
        Date expiracion = new Date(System.currentTimeMillis() + diasExpiracion * 24L * 60 * 60 * 1000);
        Date fin = finDeSesion(inicioSesion);
        if (expiracion.after(fin)) expiracion = fin;

        RefreshToken nuevo = RefreshToken.builder()
                .tokenHash(hashear(raw))
                .userId(userId)
                .familyId(familyId)
                .revocado(false)
                .creadoEn(new Date())
                .inicioSesion(inicioSesion)
                .expiracion(expiracion)
                .build();

        repo.save(nuevo);

        return new RefreshTokenPair(raw, expiracion, userId);
    }

    // 512 bits de entropía, codificados en Base64 URL-safe (apto para cookie)
    private String generarTokenCrudo() {
        byte[] bytes = new byte[64];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashear(String valor) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(valor.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 siempre está disponible en la JVM estándar; no debería ocurrir nunca
            throw new IllegalStateException("Algoritmo de hash no disponible", e);
        }
    }
}