package com.sena.goldenbooking.compartido.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import com.sena.goldenbooking.compartido.web.Visitante;

class AvisosSeguridadCorreoTest {

    private static final String BOTON = "href=\"https://club.test/forgot\"";

    private final GmailScriptClient gmail = mock(GmailScriptClient.class);
    private final ArgumentCaptor<String> asunto = ArgumentCaptor.forClass(String.class);
    private EmailService email;

    @BeforeEach
    void setUp() {
        when(gmail.activo()).thenReturn(true);
        email = new EmailService(mock(JavaMailSender.class), gmail, mock(BrevoClient.class));
        ReflectionTestUtils.setField(email, "frontendUrl", "https://club.test");
    }

    private String enviadoA(String destinatario) {
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(gmail).enviar(eq(destinatario), asunto.capture(), html.capture(), eq(true), any());
        assertThat(html.getValue()).doesNotContain("{web}", "%s", "null");
        return html.getValue();
    }

    @Test
    void elIngresoDiceDondeYConQueSinMostrarLaIp() {
        email.enviarAvisoIngresoAdmin("jefe@correo.com", "jefe", new Visitante("Cerca de Bogotá, Colombia", "Chrome en Windows"));

        assertThat(enviadoA("jefe@correo.com"))
                .contains("jefe", "Cuándo", "Cerca de Bogotá, Colombia", "Chrome en Windows", BOTON)
                .doesNotContainPattern("\\d+\\.\\d+\\.\\d+\\.\\d+");
    }

    @Test
    void loQueNoSeSabeNoSeMuestra() {
        email.enviarAvisoIngresoAdmin("jefe@correo.com", "jefe", new Visitante(null, null));

        assertThat(enviadoA("jefe@correo.com")).contains("Cuándo", BOTON).doesNotContain("Dónde", "Dispositivo");
    }

    /** Con el mismo asunto, Gmail los agrupa y esconde lo repetido (también el botón). */
    @Test
    void elAsuntoLlevaLaFecha() {
        email.enviarAvisoIngresoAdmin("jefe@correo.com", "jefe", new Visitante(null, null));

        enviadoA("jefe@correo.com");
        assertThat(asunto.getValue()).matches("Nuevo ingreso de administrador · \\d{1,2} \\p{L}+\\.?, \\d{1,2}:\\d{2}.*");
    }

    @Test
    void elAvisoDePasswordDiceComoRecuperarLaCuenta() {
        email.enviarAvisoPasswordCambiada("ana@correo.com", "ana");

        assertThat(enviadoA("ana@correo.com")).contains("ana", "contraseña de tu cuenta cambió", BOTON);
    }

    @Test
    void elAvisoDeCorreoOcultaElNuevoYNoMandaARecuperarLaPassword() {
        email.enviarAvisoCorreoCambiado("ana@correo.com", "ana", "ladron@malo.com");

        assertThat(enviadoA("ana@correo.com")).contains("l•••@malo.com", "Responde a este correo")
                .doesNotContain("ladron@malo.com", "/forgot");
    }

    @Test
    void elNombreDeUsuarioNoPuedeMeterHtml() {
        email.enviarAvisoPasswordCambiada("ana@correo.com", "<img src=x>");

        assertThat(enviadoA("ana@correo.com")).contains("&lt;img src=x&gt;").doesNotContain("<img");
    }
}
