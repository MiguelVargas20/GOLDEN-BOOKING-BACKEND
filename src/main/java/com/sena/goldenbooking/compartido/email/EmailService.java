package com.sena.goldenbooking.compartido.email;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import com.sena.goldenbooking.compartido.config.ZonaHoraria;
import com.sena.goldenbooking.compartido.web.Visitante;
import jakarta.mail.internet.MimeMessage;
import net.fortuna.ical4j.data.CalendarOutputter;
import net.fortuna.ical4j.model.Calendar;
import net.fortuna.ical4j.model.component.VEvent;
import net.fortuna.ical4j.model.property.*;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class EmailService {

    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("d 'de' MMMM 'a las' h:mm a", Locale.forLanguageTag("es-CO"));

    private static final DateTimeFormatter FECHA_CORTA =
            DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.forLanguageTag("es-CO"));

    private static final String BOTON_CAMBIAR_PASSWORD = """
            <a href="{web}/forgot" style="display:inline-block;background:#f68b1e;color:#1a1a2e;padding:12px 28px;border-radius:8px;text-decoration:none;font-weight:600;margin-top:5px;">
                        No fui yo: cambiar mi contraseña
                    </a>""";

    private final JavaMailSender mailSender;
    // Hostings que bloquean SMTP, como Render: ver enviarPorHttps
    private final GmailScriptClient gmail;
    private final BrevoClient brevo;

    // URL base del frontend — configurable vía app.frontend.url
    // (antes hardcodeada como "http://localhost:5173" en cada método)
    @Value("${app.frontend.url}")
    private String frontendUrl;

    public EmailService(JavaMailSender mailSender, GmailScriptClient gmail, BrevoClient brevo) {
        this.mailSender = mailSender;
        this.gmail = gmail;
        this.brevo = brevo;
    }

    // FIX hallazgo #10: @Async saca el envío del hilo de la petición HTTP. El
    // llamador ya no espera a que Gmail responda para poder devolver su propia
    // respuesta al frontend.
    @Async
    public void enviarCorreoSimple(String destinatario, String asunto, String cuerpo) {
        if (noEntregable(destinatario)) return;
        // Al ser @Async, un error aquí ya no le llega a quien llamó: se
        // registra en el log para que no se pierda en silencio.
        try {
            if (enviarPorHttps(destinatario, asunto, cuerpo, false, Map.of())) return;
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setTo(destinatario);
            mensaje.setSubject(asunto);
            mensaje.setText(cuerpo);
            mailSender.send(mensaje);
            log.info("Correo enviado a {} ({})", destinatario, asunto);
        } catch (Exception e) {
            log.error("No se pudo enviar el correo a {} ({}): {}", destinatario, asunto, e.getMessage());
        }
    }

    /**
     * Envía un correo con contenido HTML (necesario para botones,
     * colores de marca, etc. — un correo de texto plano no soporta eso).
     */
    @Async
    public void enviarCorreoHtml(String destinatario, String asunto, String html) {
        if (noEntregable(destinatario)) return;
        try {
            if (enviarPorHttps(destinatario, asunto, html, true, Map.of())) return;
            MimeMessage mensaje = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, true, "UTF-8");
            helper.setTo(destinatario);
            helper.setSubject(asunto);
            helper.setText(html, true); // true = el contenido es HTML
            mailSender.send(mensaje);
        } catch (Exception e) {
            throw new RuntimeException("No se pudo enviar el correo: " + e.getMessage());
        }
    }

    @Async
    public void enviarCorreoVerificacion(String destinatario, String token) {
        String urlVerificacion = frontendUrl + "/verificar-cuenta?token=" + token;
        String html = """
                <div style="font-family: 'Poppins', sans-serif; max-width: 500px; margin: auto; padding: 30px; border-radius: 12px; border: 1px solid #eee;">
                    <h2 style="color: #1a1a2e;">Bienvenido a <span style="color:#f68b1e;">Golden Booking</span></h2>
                    <p style="color: #4a5568;">Gracias por registrarte. Para activar tu cuenta, confirma tu correo haciendo clic en el siguiente botón:</p>
                    <a href="%s" style="display:inline-block; background:#f68b1e; color:#fff; padding:12px 28px; border-radius:8px; text-decoration:none; font-weight:600; margin-top:15px;">
                        Verificar mi cuenta
                    </a>
                    <p style="color: #a0aec0; font-size: 0.85rem; margin-top: 25px;">Si no creaste esta cuenta, ignora este correo.</p>
                </div>
                """.formatted(urlVerificacion);

        enviarCorreoHtml(destinatario, "Verifica tu cuenta - Golden Booking", html);
    }

    @Async
    public void enviarCorreoRecuperacion(String destinatario, String token) {
        String urlRecuperacion = frontendUrl + "/restablecer-password?token=" + token;
        String html = """
                <div style="font-family: 'Poppins', sans-serif; max-width: 500px; margin: auto; padding: 30px; border-radius: 12px; border: 1px solid #eee;">
                    <h2 style="color: #1a1a2e;">Recupera tu contraseña</h2>
                    <p style="color: #4a5568;">Recibimos una solicitud para restablecer tu contraseña. Este enlace es válido por 1 hora:</p>
                    <a href="%s" style="display:inline-block; background:#f68b1e; color:#fff; padding:12px 28px; border-radius:8px; text-decoration:none; font-weight:600; margin-top:15px;">
                        Restablecer contraseña
                    </a>
                    <p style="color: #a0aec0; font-size: 0.85rem; margin-top: 25px;">Si no solicitaste esto, ignora este correo — tu contraseña actual sigue siendo válida.</p>
                </div>
                """.formatted(urlRecuperacion);

        enviarCorreoHtml(destinatario, "Recupera tu contraseña - Golden Booking", html);
    }

    /** Si no lo hizo el dueño de la cuenta, se entera a tiempo para recuperarla. */
    @Async
    public void enviarAvisoPasswordCambiada(String destinatario, String usuario) {
        enviarAviso(destinatario, "Tu contraseña cambió", usuario,
                "La contraseña de tu cuenta cambió y se cerraron las sesiones abiertas.",
                Map.of(), BOTON_CAMBIAR_PASSWORD);
    }

    /** @param visitante desde dónde y con qué entró; lo que no se sepa no se muestra */
    @Async
    public void enviarAvisoIngresoAdmin(String destinatario, String usuario, Visitante visitante) {
        Map<String, String> datos = new LinkedHashMap<>();
        if (visitante.lugar() != null) datos.put("Dónde", "Cerca de " + visitante.lugar());
        if (visitante.dispositivo() != null) datos.put("Dispositivo", visitante.dispositivo());
        enviarAviso(destinatario, "Nuevo ingreso de administrador", usuario,
                "Alguien entró con tu cuenta de administrador.", datos, BOTON_CAMBIAR_PASSWORD);
    }

    /**
     * Va al correo anterior. Sin botón: el enlace para recuperar la contraseña ya
     * llegaría al correo nuevo, así que solo la administración puede devolver la cuenta.
     */
    @Async
    public void enviarAvisoCorreoCambiado(String destinatario, String usuario, String correoNuevo) {
        enviarAviso(destinatario, "El correo de tu cuenta cambió", usuario,
                "Desde ahora los avisos de tu cuenta llegan a otro correo.",
                Map.of("Correo nuevo", ocultar(correoNuevo)),
                "<p style=\"color:#4a5568;\"><strong>¿No fuiste tú?</strong> Responde a este correo cuanto antes y te ayudamos a recuperar tu cuenta.</p>");
    }

    /** "ana.paz@gmail.com" → "a•••@gmail.com" */
    private static String ocultar(String correo) {
        int arroba = correo.indexOf('@');
        return correo.charAt(0) + "•••" + correo.substring(Math.max(arroba, 1));
    }

    /**
     * Aviso de seguridad con el mismo aspecto de los demás correos. La fecha va también en
     * el asunto: Gmail agrupa los correos con el mismo asunto y esconde lo que se repite,
     * que aquí es justo lo que hay que hacer si no fue uno.
     */
    private void enviarAviso(String destinatario, String titulo, String usuario, String mensaje,
            Map<String, String> datos, String siNoFuiste) {
        LocalDateTime ahora = ZonaHoraria.ahora();
        StringBuilder filas = new StringBuilder(fila("Cuándo", FECHA.format(ahora)));
        datos.forEach((nombre, valor) -> filas.append(fila(nombre, valor)));

        enviarCorreoHtml(destinatario, titulo + " · " + FECHA_CORTA.format(ahora), """
                <div style="font-family:'Poppins',Arial,sans-serif;max-width:500px;margin:auto;padding:30px;border-radius:12px;border:1px solid #eee;">
                    <h2 style="color:#1a1a2e;margin-top:0;">%s</h2>
                    <p style="color:#4a5568;">Hola, <strong>%s</strong>. %s</p>
                    <table role="presentation" style="width:100%%;background:#f7f7f9;border-radius:8px;padding:8px 14px;margin:18px 0;">%s</table>
                    <p style="color:#4a5568;">Si fuiste tú, no tienes que hacer nada.</p>
                    %s
                    <p style="color:#718096;font-size:0.85rem;margin:25px 0 0;">Golden Booking · Club Valle Dorado</p>
                </div>
                """.formatted(titulo, HtmlUtils.htmlEscape(usuario, "UTF-8"), mensaje, filas,
                        siNoFuiste.replace("{web}", frontendUrl)));
    }

    private static String fila(String nombre, String valor) {
        return """
                <tr><td style="color:#718096;padding:6px 12px 6px 0;white-space:nowrap;">%s</td>\
                <td style="color:#1a1a2e;font-weight:600;padding:6px 0;">%s</td></tr>""".formatted(nombre, HtmlUtils.htmlEscape(valor, "UTF-8"));
    }

    /**
     * Envía la confirmación de una reserva con un archivo .ics adjunto,
     * que el usuario puede abrir para agregar el evento directo a su
     * Google Calendar, Outlook, etc.
     */
    @Async
    public void enviarConfirmacionReserva(String destinatario, String tituloEvento,
            String descripcionHtml, LocalDateTime inicio, LocalDateTime fin) {
        if (noEntregable(destinatario)) return;
        try {
            // 1. Construir el .ics en memoria
            byte[] icsBytes = generarIcs(tituloEvento, inicio, fin);

            if (enviarPorHttps(destinatario, "Confirmación de tu reserva - " + tituloEvento,
                    descripcionHtml, true, Map.of("reserva.ics", icsBytes))) return;

            // 2. Armar el correo con adjunto
            MimeMessage mensaje = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, true, "UTF-8"); // true = multipart, permite adjuntos
            helper.setTo(destinatario);
            helper.setSubject("Confirmación de tu reserva - " + tituloEvento);
            helper.setText(descripcionHtml, true);
            helper.addAttachment("reserva.ics", () -> new java.io.ByteArrayInputStream(icsBytes), "text/calendar");

            mailSender.send(mensaje);
        } catch (Exception e) {
            throw new RuntimeException("No se pudo enviar la confirmación: " + e.getMessage());
        }
    }

    /**
     * Gmail primero (conserva la dirección oficial) y Brevo de respaldo.
     * @return false si ninguno está configurado: el correo sale por SMTP.
     */
    private boolean enviarPorHttps(String destinatario, String asunto, String contenido, boolean html,
            Map<String, byte[]> adjuntos) {
        if (gmail.activo()) {
            try {
                gmail.enviar(destinatario, asunto, contenido, html, adjuntos);
                log.info("Correo enviado a {} ({}) por Gmail", destinatario, asunto);
                return true;
            } catch (RuntimeException e) {
                if (!brevo.activo()) throw e;
                log.warn("Gmail no pudo enviar el correo, sale por Brevo: {}", e.getMessage());
            }
        }
        if (!brevo.activo()) return false;
        brevo.enviar(destinatario, asunto, contenido, html, adjuntos);
        log.info("Correo enviado a {} ({}) por Brevo", destinatario, asunto);
        return true;
    }

    /** Dominio reservado (RFC 2606) que usa la cuenta demo: enviarle gastaría la cuota y rebotaría. */
    private static boolean noEntregable(String destinatario) {
        return destinatario != null && destinatario.endsWith(".invalid");
    }

    private byte[] generarIcs(String titulo, LocalDateTime inicio, LocalDateTime fin) throws Exception {
        Calendar calendario = new Calendar();
        calendario.getProperties().add(new ProdId("-//Golden Booking//Reservas//ES"));
        calendario.getProperties().add(Version.VERSION_2_0);
        calendario.getProperties().add(CalScale.GREGORIAN);

        Date fechaInicio = Date.from(inicio.atZone(ZonaHoraria.ZONA).toInstant());
        Date fechaFin = Date.from(fin.atZone(ZonaHoraria.ZONA).toInstant());

        // En UTC ("...Z"): sin esto ical4j escribe una hora "flotante" formateada
        // con la zona del servidor (UTC en AWS) y el calendario del usuario la
        // interpreta como hora local de Colombia, corriendo el evento 5h.
        net.fortuna.ical4j.model.DateTime dtInicio = new net.fortuna.ical4j.model.DateTime(fechaInicio);
        net.fortuna.ical4j.model.DateTime dtFin = new net.fortuna.ical4j.model.DateTime(fechaFin);
        dtInicio.setUtc(true);
        dtFin.setUtc(true);

        VEvent evento = new VEvent(dtInicio, dtFin, titulo);
        evento.getProperties().add(new Uid(java.util.UUID.randomUUID().toString()));

        calendario.getComponents().add(evento);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new CalendarOutputter().output(calendario, out);
        return out.toByteArray();
    }
}
