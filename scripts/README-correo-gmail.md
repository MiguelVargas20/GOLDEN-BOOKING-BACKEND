# Correos desde la cuenta real de Gmail

Con esto los correos de la web publicada salen de la cuenta oficial de Gmail y no de
`…@brevosend.com`. Es gratis y permite 100 destinatarios al día. El programa solo pide
permiso para **enviar** correos, no para leerlos.

## 1. Crear el programa en Google
1. Abre <https://script.google.com> **con la cuenta oficial de Golden Booking** (mira la
   foto de arriba a la derecha: los correos saldrán de esa cuenta).
2. **Nuevo proyecto**. Borra lo que aparece y pega todo [`correo-gmail.gs`](correo-gmail.gs).
3. Ponle de nombre `Correos Golden Booking` y guarda.

## 2. Crear la clave
1. En la barra de arriba elige la función `crearClave` y pulsa **Ejecutar**.
2. Google pide permiso. Como el programa es tuyo y no está publicado, avisa que no está
   verificado: **Configuración avanzada → Ir a Correos Golden Booking → Permitir**.
3. En el **Registro de ejecución** aparece `GMAIL_SCRIPT_CLAVE = …`. Copia lo que va
   después del `=`. Es un secreto: no lo compartas ni lo subas a git.

Si la ejecutas otra vez, crea una clave nueva y la anterior deja de servir.

## 3. Publicarlo
1. **Implementar → Nueva implementación** → engranaje → **Aplicación web**.
2. **Ejecutar como:** Yo. **Quién tiene acceso:** Cualquier usuario (no "con una cuenta de Google").
   Sin la clave nadie puede enviar nada.
3. **Implementar** y copia la **URL de la aplicación web**. Debe terminar en `/exec`.

## 4. Conectarlo en Render
En **Environment** agrega las dos variables y guarda:

| Variable | Valor |
| --- | --- |
| `GMAIL_SCRIPT_URL` | La URL que termina en `/exec` |
| `GMAIL_SCRIPT_CLAVE` | La clave del paso 2 |

Deja `BREVO_API_KEY` si quieres un respaldo: cuando Gmail falla, el correo sale por Brevo con
su dirección. Si la quitas, ese correo no se envía.

## Si algo falla
En los registros de Render busca `Gmail no pudo enviar el correo`:
- **La clave no coincide:** copia de nuevo la clave en Render, sin espacios.
- **Google no respondió como se esperaba:** revisa que la URL termine en `/exec` y que el acceso sea "Cualquier usuario".
- **Service invoked too many times:** se acabaron los 100 del día; vuelve solo.

Si cambias el código del programa, publícalo con **Implementar → Gestionar implementaciones →
editar → Nueva versión**; así la URL sigue siendo la misma.
