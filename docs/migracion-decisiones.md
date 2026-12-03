# Migración PHP → Spring Boot: estado y decisiones

**Proyecto:** Security Awareness Hub (SAH) — SENA ADSO, 5.º trimestre
**Última actualización:** 2026-11-27 — rama `Andres`

## 1. Estado

| Sesión de la guía | Tema | Estado | Evidencia |
|---|---|---|---|
| 4 | CRUD REST y códigos HTTP | Implementado y probado | `docs/evidencias/api/` (scripts y Postman) |
| 5 | Capas: controlador, servicio, repositorio | Implementado y probado | Paquetes `controller`, `service`, `repository` |
| 6 | Persistencia JPA con MariaDB | Implementado y probado | `docs/evidencias/sesion-6-persistencia.md` |
| 7 | DTOs, validación, errores, Spring Security | Implementado y probado | `docs/evidencias/api/README.md` |
| 7 | Credenciales en variables de entorno, usuario de BD propio | Implementado y probado (2026-11-27) | sección 8 de `database/security_awareness_hub.sql`, `.env.example` |
| 8 | Envío de correos y carga masiva por CSV | Implementado y probado con pruebas automáticas (2026-11-27) | `docs/evidencias/sesion-8-correo-csv.md` |

| Módulo | API REST | Página Thymeleaf | Pruebas automáticas |
|---|---|---|---|
| Cursos | Sí | Sí | `CursoServiceTest` |
| Empresas | Sí | Sí | Scripts y Postman |
| Usuarios (+ carga CSV) | Sí | Sí | `CargaUsuariosCsvServiceTest`, `CargaCsvIntegracionTest` |
| Evaluaciones | Sí | Sí | Scripts y Postman |
| Asignaciones y avance | `GET` y `PATCH …/avance` | Sí | `AsignacionServiceTest`, `AsignacionIntegracionTest` |
| Reportes | — (solo interfaz) | Sí | `ReporteServiceTest` |

**Pendientes funcionales**

- Preguntas y opciones de las evaluaciones: no hay banco de preguntas (las tablas `preguntas` y `opciones` del PHP se retiraron en D24). La calificación la registra el administrador (D29); un cuestionario que califique solo queda para después.
- Exportación de reportes (PDF/Excel).
- El contenido de la página del curso (`course.html`) es estático: el avance real del estudiante está en "Mis capacitaciones".
- Recuperación de contraseña: no hay (la del PHP era insegura, H17). Hoy el administrador cambia la clave desde Usuarios.

## 2. Hallazgos del código PHP original

- El SQL original tenía `usuarios`, `cursos`, `evaluaciones`, `preguntas`, `opciones` y `empresas`, pero **no** tenía tablas de asignaciones ni de resultados. `ReporteController.php` decía que el reporte de resultados "todavía no está implementado". La tabla `asignaciones` se creó con `database/migracion_001_roles_empresas_asignaciones.sql`. La de resultados (calificaciones) sigue pendiente.
- El admin semilla usaba BCrypt `$2y$12$`, y `BCryptPasswordEncoder` de Spring lo acepta (verificado el 2026-11-27). Los usuarios del PHP pueden entrar sin cambiar su contraseña.
- El PHP validaba en los controladores y respondía `{success, message, data}` en snake_case. En Spring las validaciones están en servicios y DTOs, el JSON va en camelCase y la respuesta es el objeto mismo. Los errores tienen un formato único (`ErrorRespuestaDTO`).
- `courses.php` guardaba el estado con `(int)` sobre `"activo"/"inactivo"`, lo que corrompía el `ENUM`. Ya estaba corregido en el MVC PHP y en Spring se maneja como enumeración.

Análisis del ejercicio complementario "Gestor de Tareas" (Thymeleaf + login): [`gestor-tareas-analisis.md`](gestor-tareas-analisis.md).

## 3. Decisiones que se apartan de las guías o del PHP

| # | Fecha | Decisión | Guía / PHP decía | Motivo |
|---|---|---|---|---|
| D1 | 2026-11 | Interfaz con **Vaadin** además de la API REST (**reemplazada por Thymeleaf, ver D18**) | Las guías solo hacen API REST | El producto se evalúa con interfaz (ítem 1 de la lista). Vaadin usa los mismos servicios que la API, así las reglas no se duplican |
| D2 | 2026-11 | Paquete base `com.sah`, organizado **por capa** (`controller`, `service`…) | `com.securityhub`, por módulo | Ya estaba construido así y probado. Renombrar todo no cambia el comportamiento y arriesga la entrega |
| D3 | 2026-11 | `ddl-auto=validate` | `update` (solo para aprender) | La BD tiene datos reales; `validate` impide que Hibernate altere tablas. Los cambios de esquema van en `database/migracion_*.sql` |
| D4 | 2026-11 | **MariaDB de XAMPP** | MySQL 8 en Docker | Es el motor del entorno del SENA y del PHP original; no hay Docker en el equipo. El SQL es compatible |
| D5 | 2026-11 | Ids `Integer` | `Long` desde la Sesión 6 | Las columnas son `INT` en el SQL original; con `validate`, `Long` exige cambiar el esquema |
| D6 | 2026-11 | Roles `admin`, `admin_empresa`, `empleado` (se muestra "Estudiante") | `USER` y `ADMIN` | Son los roles del PHP y de la BD. `admin_empresa` hace falta para el seguimiento por empresa |
| D7 | 2026-11 | Dos cadenas de seguridad: HTTP Basic sin sesión para `/api/**` y formulario de login para las páginas | Solo HTTP Basic | La interfaz web necesita sesión y CSRF; la API no |
| D8 | 2026-11 | Sin `DELETE` (405); se desactiva con `PATCH /{id}/estado` | `DELETE` → 204 | Las claves foráneas `ON DELETE RESTRICT` protegen el historial de asignaciones |
| D9 | 2026-11 | Relaciones JPA (`@ManyToOne`) con `@EntityGraph` | La guía 6 no trae relaciones | SAH las necesita (usuario–empresa, asignación–curso). `@EntityGraph` evita consultas N+1 |
| D10 | 2026-11-27 | Usuario de BD `sah_app` (solo `SELECT/INSERT/UPDATE/DELETE`) y `.env` local importado con `spring.config.import` | Variables de entorno | Igual que la guía, más un `.env` ignorado por Git para no tener que exportar variables en cada terminal |
| D11 | 2026-11-27 | La carga CSV identifica la empresa por **NIT** y no admite el rol `admin` | — | El NIT es lo que conoce quien prepara el archivo; un archivo no debe poder crear administradores del sistema |
| D12 | 2026-11-27 | Contraseña temporal aleatoria enviada por correo | — | El CSV no debe traer contraseñas. Riesgo: falta obligar a cambiarla (R3 en `docs/calidad/hallazgos-y-riesgos.md`) |
| D13 | 2026-11-27 | Correos por eventos (`@TransactionalEventListener(AFTER_COMMIT)` + `@Async`) | Envío directo desde el servicio | No se avisa de datos revertidos, y un SMTP lento no bloquea la petición |
| D14 | 2026-11-27 | Pruebas automáticas JUnit 5 + Mockito + MockMvc + GreenMail | Solo Postman | Ítem 8 de la lista: pruebas funcionales y de integración documentadas y repetibles |
| D15 | 2026-11-27 | Avance del estudiante paso a paso (`pendiente → progreso → completado`) | El PHP no lo tenía | Sin avance, los reportes de la empresa siempre marcaban 0 % |
| D16 | 2026-11-27 | Datos iniciales con `CommandLineRunner` (`config/DatosIniciales`): crea el admin solo si no hay ninguno activo, con `ADMIN_CORREO`/`ADMIN_PASSWORD` | Guía 6 y ejercicio Gestor de Tareas: `DataInitializer` con claves fijas | Mismo propósito que `crear_admin.php`, sin contraseñas en el código ni duplicar el admin en cada arranque |
| D17 | 2026-11-27 | Decisión "API REST, páginas o ambas": **ambas** (aplicada con Thymeleaf en D18) | Ejercicio Gestor de Tareas (Thymeleaf) | Ver `gestor-tareas-analisis.md`. Las dos cadenas de seguridad que propone el ejercicio ya estaban hechas |
| D18 | 2026-11-28 | **Interfaz con Thymeleaf** siguiendo el orden del ejercicio Gestor de Tareas (`config/`, `controller/` con `@Controller` y `LoginController`, `templates/`). Se retira Vaadin. Las plantillas usan el HTML y **los mismos archivos CSS de `frontend/`**: Maven los copia a `static/` al compilar | D1 (Vaadin) | El equipo pidió que las pantallas en Java usen el CSS del frontend; Vaadin genera su propio HTML y no puede. Thymeleaf es lo que enseña el ejercicio |
| D19 | 2026-11-28 | Los formularios web enlazan el **DTO** con `@Valid` (no la entidad) y llaman al servicio | Ejercicio: entidad con `@ModelAttribute` y repositorio en el controlador | Reglas de las sesiones 5 y 7; las mismas validaciones que la API |
| D20 | 2026-11-28 | Exportación de reportes a CSV (`/reportes/exportar`) | `export_reporte.php` | Recupera una función del PHP que faltaba en Java |
| D21 | 2026-11-28 | **Se retira el código PHP** (backend MVC y páginas PHP, 49 archivos). `frontend/` queda solo con CSS, imágenes y la landing; Maven copia `Landing_Page/` a la app (`/landing/`). `course.php` pasa a `course.html` protegido por Spring Security. No se migran el registro público ni la recuperación de contraseña | — | Spring Boot cubre todas sus funciones. El registro público no aplica (los usuarios los crea el admin o el CSV) y la recuperación del PHP era insegura (H17)
| D22 | 2026-12-02 | **Vuelve la interfaz Vaadin** (pantallas en Java, `com.sah.views`) y se retiran Thymeleaf y sus plantillas `.html` del backend (reemplaza D18). El tema `sah.css` vive en `frontend/Interface_Administrador/css/` y Maven lo copia a `/styles/`. La exportación CSV de D20 pasa a botones de descarga en `ReporteView` | D18 (Thymeleaf) | Pedido del equipo: las pantallas deben ser archivos Java (no `.html`) y lo visual debe estar en `frontend/`, no en `backend/` |
| D23 | 2026-12-02 | **Solo el administrador de empresa crea estudiantes**, en su propia empresa (la toma de la sesión, no del formulario). Cualquier otro rol, incluido el administrador del sistema, recibe 403 en la API (`/api/estudiantes`, `/api/usuarios` con rol `empleado`), en la vista (`EstudianteView`) y en el servicio (`UsuarioService#registrarEstudiante`). La carga CSV del administrador solo admite `admin_empresa` | Antes el administrador del sistema creaba estudiantes | Requisito del proyecto; la validación está en el servidor, no solo en el menú |
| D24 | 2026-12-02 | **Un solo script SQL** (`database/security_awareness_hub.sql`) para MySQL 8, MariaDB 10.6+ y Workbench, con datos de prueba; se retiran `migracion_001` y `crear_usuario_app.sql` (el usuario `sah_app` pasa a la sección 8 del script, comentada) | Dos scripts que había que correr en orden | La migración tenía un `CHECK` sobre columnas con `ON UPDATE CASCADE`, que MySQL 8 rechaza (error 3823) |
| D25 | 2026-12-02 | Diseño responsive (desde 360 px): menú lateral colapsable de Vaadin, tablas con desplazamiento horizontal, controles de 44 px en celular; menús de la landing y del curso con ☰ hecho solo con CSS | El menú del curso desaparecía en celular | Requisito del proyecto; sin JavaScript propio |
| D26 | 2026-12-03 | **Limpieza de archivos sin uso** tras volver a Vaadin: CSS de las plantillas (`dashboard.css`, `usuarios.css`…), `frontend/authentication/`, imágenes de la landing que ninguna página usa, `restablecer_clave.php` (la clave se cambia en la pantalla Usuarios), DTOs y métodos que solo usaban las páginas Thymeleaf | — | Que el repositorio solo tenga lo que la app usa. Todo sigue en el historial de git |
| D27 | 2026-12-03 | **Las vistas solo llaman servicios**, nunca repositorios (`EmpresaView` y `EvaluacionView` guardaban directo en el repositorio, sin las validaciones de la API) | H13 | Una sola fuente de reglas: pantalla y API validan igual |
| D28 | 2026-12-03 | **Carga CSV de estudiantes para el administrador de empresa** (`/api/estudiantes/carga-csv` y pantalla Estudiantes); basta `nombres;apellidos;correo` y todos quedan en su empresa | D23 dejó sin carga masiva de estudiantes | Recupera la carga masiva respetando D23 |
| D29 | 2026-12-03 | **Calificaciones de evaluaciones**: columna `asignaciones.calificacion` (0 a 100) en el script único, con `CHECK` que solo la permite en evaluaciones completadas. La registra el administrador o el administrador de la empresa del estudiante (pantalla Asignaciones → "Calificar" y `PATCH /api/asignaciones/{id}/calificacion`); aprueba quien alcanza el `porcentaje_aprobacion` de la evaluación. El estudiante ve su nota en "Mis capacitaciones"; Reportes muestra resultados por evaluación (y su CSV) y Seguimiento el promedio por estudiante | Reportes mostraba "calificaciones: pendiente" | No había dónde guardar notas. El estudiante no se califica a sí mismo: la nota la pone quien evalúa |
| D30 | 2026-12-03 | **Aviso por correo al crear una cuenta desde el formulario o la API** (admin → administrador de empresa; administrador de empresa → estudiante): asunto "Tu cuenta en Security Awareness Hub fue creada", con usuario, rol, empresa y enlace al login (`APP_URL`), **sin la contraseña**. Se envía después del commit, como los demás correos | Solo la carga CSV avisaba por correo | Que la persona sepa que tiene cuenta. La contraseña la eligió quien creó la cuenta y se entrega en persona: enviarla por correo la expondría, y la plataforma aún no obliga a cambiarla (R3) |
| D31 | 2026-12-03 | **Cuentas nuevas con contraseña temporal y cambio obligatorio** (complementa D30). Al crear un estudiante o un administrador de empresa ya no hace falta escribir contraseña: el sistema genera una temporal (12 caracteres, `SecureRandom`), la envía en el correo de bienvenida —igual que la carga CSV— y la muestra una sola vez a quien creó la cuenta, por si el correo no llega. Columna `usuarios.debe_cambiar_clave` en el script único: mientras esté en 1, toda pantalla lleva a "Crea tu contraseña" (`CambiarClaveView`) y la API responde 403. Si quien crea la cuenta sí escribe una contraseña, se usa esa y se avisa sin clave (D30) | D30: la contraseña la escribía quien creaba la cuenta | Mismo flujo para uno o para cincuenta usuarios, y solo la persona conoce su contraseña final. Cierra el riesgo R3 |

## 4. Cómo ejecutar el proyecto

```powershell
# 1. Base de datos (XAMPP encendido): importar
#    database/security_awareness_hub.sql   (script único, con datos de prueba)
#    (usuario sah_app para no usar root: sección 8 del mismo script)
# 2. Credenciales locales
cd backend\spring-boot
copy .env.example .env      # y escribir DB_PASSWORD
# 3. Pruebas y arranque
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run   # http://localhost:8080
```
