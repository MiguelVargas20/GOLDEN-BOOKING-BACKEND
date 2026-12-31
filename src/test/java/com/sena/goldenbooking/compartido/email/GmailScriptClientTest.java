package com.sena.goldenbooking.compartido.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/** Contra un servidor local que responde como Google: 302 y la respuesta en otra dirección. */
class GmailScriptClientTest {

    private HttpServer servidor;
    private final List<String> peticiones = new CopyOnWriteArrayList<>();
    private String respuesta = "{\"ok\":true}";
    private int estadoPost = 302;

    @BeforeEach
    void levantarServidor() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/", intercambio -> {
            peticiones.add(intercambio.getRequestMethod() + " " + intercambio.getRequestURI() + " "
                    + new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            if (intercambio.getRequestMethod().equals("POST")) {
                intercambio.getResponseHeaders().add("Location", base() + "/respuesta");
                intercambio.sendResponseHeaders(estadoPost, -1);
            } else {
                byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
                intercambio.sendResponseHeaders(200, bytes.length);
                intercambio.getResponseBody().write(bytes);
            }
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void apagarServidor() {
        servidor.stop(0);
    }

    private String base() {
        return "http://localhost:" + servidor.getAddress().getPort();
    }

    private GmailScriptClient cliente() {
        return new GmailScriptClient(" " + base() + "/exec ", " clave-secreta ");
    }

    private void enviarAviso() {
        cliente().enviar("laura@correo.com", "Aviso", "Hola", false, Map.of());
    }

    @Test
    void soloSeActivaConDireccionYClave() {
        assertThat(new GmailScriptClient("", "clave").activo()).isFalse();
        assertThat(new GmailScriptClient("https://script.google.com/x/exec", " ").activo()).isFalse();
        assertThat(cliente().activo()).isTrue();
    }

    @Test
    void enviaUnaSolaVezYSigueLaRedireccionSinRepetirLaClave() {
        cliente().enviar("laura@correo.com", "Confirmación", "<b>Hola</b>", true,
                Map.of("reserva.ics", "BEGIN".getBytes(StandardCharsets.UTF_8)));

        assertThat(peticiones).hasSize(2);
        assertThat(peticiones.get(0)).startsWith("POST /exec {")
                .contains("\"clave\":\"clave-secreta\"", "\"para\":\"laura@correo.com\"",
                        "\"asunto\":\"Confirmación\"", "\"contenido\":\"<b>Hola</b>\"", "\"html\":true",
                        "\"nombre\":\"reserva.ics\"", "\"tipo\":\"text/calendar\"", "\"datos\":\"QkVHSU4=\"");
        assertThat(peticiones.get(1)).isEqualTo("GET /respuesta ");
    }

    @Test
    void siGoogleDiceQueNoEnvioEsUnError() {
        respuesta = "{\"ok\":false,\"error\":\"La clave no coincide\"}";
        assertThatThrownBy(this::enviarAviso).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("La clave no coincide");
    }

    @Test
    void unaPaginaDeInicioDeSesionNoCuentaComoEnviado() {
        respuesta = "<!doctype html><title>Sign in</title>";
        assertThatThrownBy(this::enviarAviso).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Cualquier usuario");
        respuesta = "";
        assertThatThrownBy(this::enviarAviso).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void elErrorNoMuestraLaDireccionDelPrograma() {
        estadoPost = 404;
        assertThatThrownBy(this::enviarAviso).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GMAIL_SCRIPT_URL")
                .hasMessageNotContaining("/exec").hasMessageNotContaining("clave-secreta").hasNoCause();
        servidor.stop(0);
        assertThatThrownBy(this::enviarAviso).isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("/exec");
    }
}
