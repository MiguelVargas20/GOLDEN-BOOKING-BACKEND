package com.sena.goldenbooking.compartido.email;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Envío de correos desde la cuenta real de Gmail, con el programa de
 * {@code scripts/correo-gmail.gs} publicado en Google Apps Script.
 *
 * Render gratis bloquea SMTP, y Brevo reemplaza los remitentes @gmail.com por
 * uno suyo; así el correo sale por HTTPS y conserva la dirección oficial.
 * Google permite 100 destinatarios al día en una cuenta gratuita.
 */
@Component
public class GmailScriptClient {

    private record Respuesta(boolean ok, String error) {}

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final String url;
    private final String clave;
    private final RestClient http;

    public GmailScriptClient(
            @Value("${app.mail.gmail-script.url:}") String url,
            @Value("${app.mail.gmail-script.clave:}") String clave) {
        this.url = url == null ? "" : url.trim();
        this.clave = clave == null ? "" : clave.trim();

        // Google procesa el POST y contesta con una redirección a la respuesta:
        // NORMAL la sigue con un GET, sin reenviar la clave ni el correo.
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(10))
                .build());
        fabrica.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient.builder().requestFactory(fabrica).build();
    }

    /** true si están la dirección del programa y su clave. */
    public boolean activo() {
        return !url.isEmpty() && !clave.isEmpty();
    }

    /**
     * @param html      true = {@code contenido} es HTML; false = texto plano
     * @param adjuntos  nombre de archivo → bytes (puede ser vacío)
     * @throws IllegalStateException si Google no confirmó el envío
     */
    public void enviar(String destinatario, String asunto, String contenido, boolean html,
            Map<String, byte[]> adjuntos) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        // En el cuerpo y no en la dirección: las direcciones quedan en los registros
        cuerpo.put("clave", clave);
        cuerpo.put("para", destinatario);
        cuerpo.put("asunto", asunto);
        cuerpo.put("contenido", contenido);
        cuerpo.put("html", html);
        cuerpo.put("adjuntos", adjuntos.entrySet().stream().map(a -> Map.of(
                "nombre", a.getKey(),
                "tipo", a.getKey().endsWith(".ics") ? "text/calendar" : "application/octet-stream",
                "datos", Base64.getEncoder().encodeToString(a.getValue()))).toList());

        Respuesta respuesta = leer(pedir(JSON.writeValueAsString(cuerpo)));
        if (!respuesta.ok()) {
            throw new IllegalStateException("Google no envió el correo: " + respuesta.error());
        }
    }

    private String pedir(String cuerpo) {
        try {
            return http.post().uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.ALL)
                    .body(cuerpo)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException | IllegalArgumentException e) {
            // Sin el mensaje original: trae la dirección completa del programa
            throw new IllegalStateException("El programa de Gmail no respondió ("
                    + e.getClass().getSimpleName() + "). Revisa GMAIL_SCRIPT_URL.");
        }
    }

    /** Si el acceso no es público, Google responde 200 con una página de inicio de sesión. */
    private static Respuesta leer(String texto) {
        try {
            Respuesta respuesta = JSON.readValue(texto == null ? "" : texto, Respuesta.class);
            if (respuesta != null) return respuesta;
        } catch (JacksonException e) {
            // cae al error de abajo
        }
        throw new IllegalStateException("Google no respondió como se esperaba. Revisa que GMAIL_SCRIPT_URL "
                + "termine en /exec y que el acceso del programa sea \"Cualquier usuario\".");
    }
}
