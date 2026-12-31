package com.sena.goldenbooking.compartido.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

class AvisosSeguridadCorreoTest {

    private final JavaMailSender correo = mock(JavaMailSender.class);
    private EmailService email;

    @BeforeEach
    void setUp() {
        email = new EmailService(correo, mock(GmailScriptClient.class), mock(BrevoClient.class));
        ReflectionTestUtils.setField(email, "frontendUrl", "https://club.test");
    }

    private SimpleMailMessage enviado() {
        ArgumentCaptor<SimpleMailMessage> mensaje = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(correo).send(mensaje.capture());
        return mensaje.getValue();
    }

    @Test
    void elAvisoDePasswordDiceComoRecuperarLaCuenta() {
        email.enviarAvisoPasswordCambiada("ana@correo.com", "ana");
        SimpleMailMessage mensaje = enviado();
        assertThat(mensaje.getTo()).containsExactly("ana@correo.com");
        assertThat(mensaje.getText()).contains("Hola, ana:", "https://club.test/forgot");
    }

    @Test
    void elAvisoDeIngresoDiceDesdeDonde() {
        email.enviarAvisoIngresoAdmin("jefe@correo.com", "jefe", "190.24.1.2");
        assertThat(enviado().getText()).contains("190.24.1.2", "https://club.test/forgot");
    }
}
