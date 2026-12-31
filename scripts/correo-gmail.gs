/**
 * Golden Booking: envía los correos del backend desde esta cuenta de Gmail.
 *
 * Render gratis bloquea SMTP, y Brevo cambia el remitente de Gmail por uno suyo.
 * Este programa corre en Google con tu cuenta, así que el remitente es el real.
 * Cómo instalarlo: scripts/README-correo-gmail.md
 */

/** Ejecútala una vez: crea la clave que va en Render como GMAIL_SCRIPT_CLAVE. */
function crearClave() {
  const clave = (Utilities.getUuid() + Utilities.getUuid()).replace(/-/g, '');
  PropertiesService.getScriptProperties().setProperty('CLAVE', clave);
  console.log('GMAIL_SCRIPT_CLAVE = ' + clave);
}

/** Lo llama el backend. Sin la clave correcta no envía nada. */
function doPost(e) {
  try {
    const clave = PropertiesService.getScriptProperties().getProperty('CLAVE');
    const pedido = JSON.parse(e.postData.contents);
    if (!clave || pedido.clave !== clave) {
      return responder({ ok: false, error: 'La clave no coincide' });
    }

    const correo = { to: pedido.para, subject: pedido.asunto, name: 'Golden Booking' };
    correo[pedido.html ? 'htmlBody' : 'body'] = pedido.contenido;
    if (pedido.adjuntos && pedido.adjuntos.length) {
      correo.attachments = pedido.adjuntos.map(function (a) {
        return Utilities.newBlob(Utilities.base64Decode(a.datos), a.tipo, a.nombre);
      });
    }
    MailApp.sendEmail(correo);
    return responder({ ok: true });
  } catch (error) {
    return responder({ ok: false, error: String(error.message || error) });
  }
}

function responder(datos) {
  return ContentService.createTextOutput(JSON.stringify(datos))
    .setMimeType(ContentService.MimeType.JSON);
}
