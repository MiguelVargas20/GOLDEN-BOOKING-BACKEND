# Golden Booking — Backend

API de reservas de canchas y habitaciones para un club: autenticación, aprobación de reservas,
socios, consumos, eventos, reportes y avisos en tiempo real. Es un proyecto de portafolio; el club es ficticio.

**Ver en vivo:** <https://golden-booking-frontend.vercel.app> → botón **Ver la demo sin registrarme**.
**Frontend:** [golden-booking-frontend](https://github.com/MiguelVargas20/GOLDEN-BOOKING-FRONTEND) (React + Vite).

## Tecnologías
Java 25, Spring Boot 4, Spring Security con JWT, MongoDB, WebSocket (STOMP), Swagger, Apache POI y OpenPDF, JUnit y Mockito, Docker.
Todo corre en planes gratis: Render (API), MongoDB Atlas M0 (base de datos) y Vercel (frontend).

## Requisitos
- Java 25 (lo exige el pom.xml)
- Maven no hace falta: el proyecto trae `./mvnw`
- MongoDB (por defecto localhost:27017; configurable con `MONGODB_URI`). La base `goldenbooking` se crea sola.

## Configuración
El archivo `application.properties` ya tiene la configuración por defecto.
Para producción configura estas variables de entorno:
- `JWT_SECRET` — clave secreta para JWT (mínimo 32 caracteres)
- `CORS_ALLOWED_ORIGINS` — orígenes del frontend separados por coma (ej: `https://golden-booking-frontend.vercel.app`). Se usa para CORS y para el WebSocket. Solo direcciones exactas: las que llevan `*` se ignoran, porque cualquiera podría crear en Vercel un sitio que coincida y robar sesiones. Para probar una vista previa, agrega su dirección completa.
- `APP_FRONTEND_URL` — URL del frontend, para los enlaces de los correos (verificar cuenta, restablecer contraseña).
- `COOKIE_SAME_SITE` — SameSite de la cookie del refresh token (por defecto `Strict`: la web reenvía `/auth` al backend desde su propia dirección, con `vercel.json`). Usa `None` solo si el frontend llama a `/auth` desde otro dominio.
- `JWT_ACCESO_MINUTOS` — minutos que sirve el token de acceso (por defecto `15`). La web lo renueva sola.
- `JWT_REFRESH_DIAS` — días que la sesión sigue abierta sin usarla (por defecto `7`).
- `JWT_SESION_MAX_DIAS` — duración máxima de una sesión desde el login, aunque se use a diario (por defecto `30`).
- `SWAGGER_ACTIVO` — `true` muestra la documentación de la API. Apagada por defecto; actívala solo en tu computador.
- `APP_ZONA_HORARIA` — zona horaria del negocio (por defecto `America/Bogota`). El servidor puede correr en UTC; esta zona se usa para las reglas de cancelación, recordatorios y el `.ics`.
- `APP_RESERVAS_CIERRE_MS` — cada cuánto corre el cierre automático de reservas (por defecto `1800000` = 30 min): finaliza las confirmadas que ya terminaron y vence las pendientes que nadie aprobó a tiempo (el cliente recibe un correo).
- `DEMO_ACTIVA` — `false` apaga la cuenta de demostración (por defecto `true`).
- `DEMO_HORAS_DATOS` — horas que duran las reservas hechas con la cuenta demo antes de borrarse (por defecto `24`).

### Detrás de un proxy HTTPS
En Render esto ya viene resuelto. En un servidor propio, el backend queda en
`localhost:8080` y un proxy (Caddy o Nginx) atiende el HTTPS del dominio y le reenvía las peticiones. `server.forward-headers-strategy=native`
hace que el backend use la IP real del cliente y el esquema `https` que envía el proxy.
Ejemplo de `Caddyfile` (Caddy obtiene y renueva solo el certificado de Let's Encrypt):
```
api.tu-dominio.com {
    reverse_proxy localhost:8080
}
```

## Correr el proyecto
```bash
./mvnw spring-boot:run
```

## Pruebas
```bash
./mvnw test
```
No necesitan MongoDB. GitHub también las corre con cada push (`.github/workflows/pruebas.yml`).

## Endpoints principales
La documentación completa (con ejemplos y "Probar") está en Swagger: `http://localhost:8080/swagger-ui.html` (corre el proyecto con `SWAGGER_ACTIVO=true`).

| Módulo | Endpoints |
|---|---|
| Autenticación | `POST /auth/login`, `POST /auth/demo` (cuenta de demostración), `POST /auth/refresh`, `POST /auth/logout`, `GET /auth/verificar-cuenta`, `POST /auth/solicitar-recuperacion`, `POST /auth/restablecer-password` |
| Usuarios | `POST /api/usuarios/registro` (público, siempre cliente), `POST /api/usuarios?rol=` (admin), `GET/PUT/DELETE /api/usuarios/**` (admin), `GET /api/usuarios/doc/{documento}` (admin; recepción solo encuentra clientes), `GET/PATCH /api/usuarios/perfil/{id}` (perfil propio) |
| Reservas deportivas | `/api/reservas/deporte` — crear (con acompañantes), mis reservas, gestión del personal (aprobar / cancelar con motivo), `PATCH /{id}/reprogramar`, `PATCH /{id}/miembros`, resumen |
| Reservas hoteleras | `/api/reservas/hotel` — crear (con acompañantes), mis reservas, gestión del personal, `PATCH /{id}/reprogramar`, `PATCH /{id}/miembros`, fechas ocupadas por habitación |
| Espacios deportivos | `/api/espacios-deportivos` — CRUD (admin), estado, imagen (GridFS) e implementos (sugeridos según el deporte si no se definen) |
| Habitaciones | `/api/habitaciones` y `/api/tipohabitaciones` — CRUD (admin), galería de hasta 5 imágenes: `POST /{id}/imagenes`, `DELETE /{id}/imagenes/{imagenId}`, `PATCH /{id}/imagenes/{imagenId}/portada`, `GET /{id}/imagenes/{imagenId}` (público) |
| Consumos | `/api/cargos` — `GET /mios` (cliente); admin y recepción: `GET /cuenta/{documento}`, `GET /pendientes`, `POST`, `PATCH /{id}/pagar`, `PATCH /cuenta/{documento}/pagar?idReserva=&soloCuentaSocio=`, `DELETE /{id}` (solo admin) |
| Eventos | `GET /api/eventos/proximos` (cualquier usuario); admin: `GET`, `POST`, `PUT /{id}`, `DELETE /{id}`, imagen `POST/DELETE /{id}/imagen` (`GET` público) |
| Socios | `GET /api/membresias/mia` (usuario en sesión); admin: `GET/PUT /config`, `GET /socios`, `PATCH /socios/{idUsuario}?tipo=` (NINGUNA, OCASIONAL o MIEMBRO) |
| Dashboard | `GET /api/dashboard?dias=14` (admin y recepción; recepción sin ingresos) |
| Calendario | `GET /api/calendario/semana?desde=2026-10-05` (admin y recepción) — ocupación semanal por espacio y habitación |
| Reportes | `GET /api/reportes`, `/api/reportes/excel`, `/api/reportes/pdf` con `?desde=&hasta=` (admin) |
| Notificaciones | `/api/notificaciones` — campana del cliente: listar, contar no leídas, marcar leídas |
| Calificaciones | `POST /api/calificaciones` (reserva finalizada, una vez), `GET /resumen?categoria=`, `GET ?categoria=&idRecurso=`, `GET /mias` |
| Mensajes | `/api/contacto` — contacto, bandeja y respuestas (admin y recepción) |
| Tiempo real | WebSocket STOMP en `/ws` (`/topic/reservas-deporte` público, `/topic/admin/reservas` admin y recepción) |

## Cuenta de demostración
`POST /auth/demo` abre una sesión de **cliente** sin contraseña, para ver la app sin registrarse. La cuenta
se crea sola la primera vez, con una contraseña aleatoria que nadie conoce. Como la comparten todos los visitantes:

- Nunca es administrador, aunque se le cambie el rol en la base de datos.
- Solo puede consultar, reservar (máximo 5 reservas activas), cancelar o reprogramar y marcar notificaciones.
  Cualquier otro cambio responde 403 (`demo/RestriccionCuentaDemo`).
- Admite 20 entradas cada 15 minutos por IP.
- Sus reservas y notificaciones se borran pasadas `DEMO_HORAS_DATOS` horas.
- No se le envían correos.

Mientras existen, sus reservas aparecen en el panel del administrador a nombre de "Visitante Demo".

## Roles
| Rol | Qué puede hacer |
|---|---|
| `ROL_CLIENTE` | Reservar para sí y gestionar sus reservas, consumos, mensajes y perfil |
| `ROL_RECEPCION` | El día a día: aprobar, cancelar y reprogramar reservas, reservar a nombre de clientes (no al suyo), cargar y cobrar consumos, calendario y mensajes. No ve ingresos ni cuentas del personal |
| `ROL_ADMIN` | Todo: además instalaciones y precios, usuarios y roles, eventos, socios, reportes y eliminar |

Las reglas están en `SecurityConfig` y se comprueban por rol en `PermisosPorRolTest`. Los roles se leen de la base
en cada petición, así que un cambio de rol vale de inmediato.

## Seguridad
- **Acceso a datos:** `AccesoADatosAjenosTest` recorre todos los endpoints y comprueba que un cliente no llegue a los datos de otro. Si agregas un endpoint, la prueba falla hasta que lo pongas en la lista que le corresponde.
- **Registro de acciones delicadas:** la colección `auditoria` guarda quién cambió un rol, creó, desactivó o eliminó una cuenta, borró algo o cambió su contraseña o su correo, y los ingresos del personal. No tiene pantalla: ábrela en Atlas (Browse Collections) y ordena con `{ fecha: -1 }`. Cada registro se borra solo a los 180 días.
- **Avisos por correo:** al cambiar la contraseña, al cambiar el correo (llega al anterior) y cada vez que entra un administrador, con la ciudad aproximada y el dispositivo.
- **Cambio de correo:** pide la contraseña actual, porque con el correo se recupera la cuenta.
- **Contraseñas:** se rechazan las fáciles de adivinar (`ReglasPassword`), aunque tengan mayúscula y número. Las que ya existen siguen sirviendo.
- **Tokens:** en la base solo queda su huella SHA-256.

## Primer usuario administrador
El registro público **siempre** crea clientes (por seguridad no acepta roles). Para el primer admin:

1. Regístrate normalmente desde el frontend.
2. En MongoDB Compass, colección `UsuarioPerfil`: pon `verificado: true` (si no configuraste el correo).
3. Colección `UsuarioAuth`: deja `rls: ["ROL_ADMIN"]` y vuelve a iniciar sesión.

Desde ahí, los demás administradores y recepcionistas se crean desde el panel (**Usuarios → Agregar usuario**), con el rol elegido y la cuenta ya verificada.

## Estructura del proyecto
El código está organizado **por módulo** (igual que el frontend). Cada módulo
tiene sus capas: `controller`, `dto`, `model`, `repository`, `service` y `mapper`.

```
com.sena.goldenbooking
├── GoldenbookingApplication
├── auditoria/            Registro de acciones delicadas
├── auth/                 Login, refresh token, logout, verificación y recuperación de contraseña, rate limit
├── demo/                 Cuenta de demostración: creación, límites y limpieza
├── usuarios/             Registro, perfil y administración de usuarios
├── habitaciones/         Habitaciones y tipos de habitación
├── reservas/             Lo común a todas las reservas: Reserva "padre", estados, reglas de
│                         aprobación/cancelación/reprogramación, historial, plantillas de correo y recordatorios
├── reservasdeportivas/   Espacios deportivos (con imágenes en GridFS) y sus reservas
├── reservashoteleras/    Reservas de habitaciones
├── calendario/           Ocupación semanal de espacios y habitaciones (admin)
├── reportes/             Reservas e ingresos por rango de fechas, en Excel (Apache POI) y PDF (OpenPDF)
├── cargos/               Consumos cargados a una reserva activa o a la cuenta de socio y su cobro
├── eventos/              Eventos del club (baile, recreación, festivales...) con imagen
├── membresias/           Programa de socios: reglas, beneficios (descuento y anticipación) y asignación
├── notificaciones/       Campana del cliente (reservas, calificar, eventos, consumos, membresía)
├── calificaciones/       Estrellas y opiniones de espacios y habitaciones
├── mensajes/             Formulario de contacto y respuestas del admin
├── security/             JWT, filtro de autenticación y reglas de acceso (SecurityConfig)
└── compartido/           Lo que usan varios módulos:
    ├── config/           MongoDB, Swagger, WebSocket, zona horaria
    ├── email/            Envío de correos (asíncrono)
    ├── exception/        Excepciones de negocio y GlobalExceptionHandler (formato único de errores)
    └── web/              Paginación segura
```

Las pruebas unitarias están en `src/test` con la misma estructura y no necesitan
MongoDB (usan Mockito):
```bash
./mvnw test
```
La prueba de arranque completo (`GoldenbookingApplicationTests`) solo corre si hay
un MongoDB disponible; si no, aparece como omitida (*skipped*) en vez de fallar.

## Despliegue en Render (Docker) + MongoDB Atlas

El repositorio trae un `Dockerfile` listo: Render lo detecta, compila el `.jar`
con Java 25 y lo corre con memoria ajustada a 512 MB (plan gratis).

1. Render → **New → Web Service** → conecta este repositorio y elige la rama que se
   despliega sola con cada push (hoy, `test`).
   Runtime: **Docker** (lo detecta solo). Plan: **Free**.
2. **Health Check Path:** `/actuator/health`.
3. **Environment** (variables):

| Variable | Valor |
| --- | --- |
| `MONGODB_URI` | Conexión de MongoDB Atlas (`mongodb+srv://…/goldenbooking?retryWrites=true&w=majority`) |
| `JWT_SECRET` | Clave larga (mínimo 32 caracteres) |
| `CORS_ALLOWED_ORIGINS` | `https://golden-booking-frontend.vercel.app` |
| `APP_FRONTEND_URL` | `https://golden-booking-frontend.vercel.app` |
| `COOKIE_SAME_SITE` | `Strict` (o no la pongas: es el valor por defecto) |
| `MAIL_USERNAME` | Correo oficial: recibe los mensajes de contacto y es el remitente en Brevo |
| `GMAIL_SCRIPT_URL` y `GMAIL_SCRIPT_CLAVE` | Envían los correos desde la cuenta real de Gmail por HTTPS (Render bloquea SMTP en el plan gratis). Cómo obtenerlas: [`scripts/README-correo-gmail.md`](scripts/README-correo-gmail.md) |
| `BREVO_API_KEY` | Respaldo si Gmail falla o pasa de 100 correos al día. Brevo muestra un remitente `…@brevosend.com` |
| `MANAGEMENT_HEALTH_MONGODB_ENABLED` | `false`: la revisión de salud no depende de la base |

`PORT` lo pone Render solo (`server.port=${PORT:8080}`). Sin las variables
de Gmail ni la de Brevo, los correos salen por SMTP (Gmail) con `MAIL_APP_PASSWORD`, como en un servidor propio.

En el plan gratis el servicio se duerme tras ~15 min sin visitas y tarda ~1 min
en despertar; el frontend muestra el aviso "Despertando el servidor" mientras tanto.
Un monitor gratuito (p. ej. UptimeRobot) que consulte `/actuator/health` cada
10 minutos lo mantiene despierto.

## Respaldos de la base de datos

- **MongoDB Atlas:** `.github/workflows/respaldo-atlas.yml` hace un respaldo cifrado cada noche con GitHub Actions (sin servidor propio). Ver [`scripts/README-respaldos.md`](scripts/README-respaldos.md#mongodb-atlas-github-actions).
- **Servidor propio:** `scripts/backup-mongo.sh` (Linux) y `scripts/backup-mongo.ps1` (Windows), con cómo programarlos y cómo restaurar en el mismo archivo.
