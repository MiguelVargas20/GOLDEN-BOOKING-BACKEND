package com.sena.goldenbooking.compartido.email;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** Gmail primero, Brevo si falla y SMTP cuando no hay ninguno de los dos. */
class OrdenDeEnvioTest {

    private final JavaMailSender smtp = mock(JavaMailSender.class);
    private final GmailScriptClient gmail = mock(GmailScriptClient.class);
    private final BrevoClient brevo = mock(BrevoClient.class);
    private final EmailService email = new EmailService(smtp, gmail, brevo);

    private void gmailFalla() {
        doThrow(new IllegalStateException("límite del día")).when(gmail)
                .enviar(anyString(), anyString(), anyString(), anyBoolean(), any());
    }

    @Test
    void conGmailTodoSalePorGmail() {
        when(gmail.activo()).thenReturn(true);
        when(brevo.activo()).thenReturn(true);
        LocalDateTime inicio = LocalDateTime.of(2027, 1, 5, 10, 0);

        email.enviarCorreoSimple("laura@correo.com", "Texto", "Hola");
        email.enviarCorreoHtml("laura@correo.com", "Html", "<b>Hola</b>");
        email.enviarConfirmacionReserva("laura@correo.com", "Tenis", "<b>Lista</b>", inicio, inicio.plusHours(1));

        verify(gmail).enviar(eq("laura@correo.com"), eq("Texto"), eq("Hola"), eq(false), any());
        verify(gmail).enviar(eq("laura@correo.com"), eq("Html"), eq("<b>Hola</b>"), eq(true), any());
        verify(gmail).enviar(eq("laura@correo.com"), eq("Confirmación de tu reserva - Tenis"), eq("<b>Lista</b>"),
                eq(true), argThat(adjuntos -> adjuntos.containsKey("reserva.ics")));
        verify(brevo, never()).enviar(anyString(), anyString(), anyString(), anyBoolean(), any());
        verifyNoInteractions(smtp);
    }

    @Test
    void siGmailFallaSalePorBrevo() {
        when(gmail.activo()).thenReturn(true);
        when(brevo.activo()).thenReturn(true);
        gmailFalla();

        email.enviarCorreoSimple("laura@correo.com", "Texto", "Hola");

        verify(brevo).enviar(eq("laura@correo.com"), eq("Texto"), eq("Hola"), eq(false), any());
    }

    @Test
    void sinBrevoUnFalloDeGmailNoRompeLaPeticion() {
        when(gmail.activo()).thenReturn(true);
        gmailFalla();

        email.enviarCorreoSimple("laura@correo.com", "Texto", "Hola");

        verify(brevo, never()).enviar(anyString(), anyString(), anyString(), anyBoolean(), any());
        verifyNoInteractions(smtp);
    }

    @Test
    void sinNingunoSalePorSmtp() {
        email.enviarCorreoSimple("laura@correo.com", "Texto", "Hola");

        verify(smtp).send(any(SimpleMailMessage.class));
    }
}
