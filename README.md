<p align="center">
  <img src="frontend/Landing_Page/assets/imagenes/Page_Readme.png" alt="Security Awareness Hub" width="1000">
</p>

## 📌 Descripción

**Security Awareness Hub** es una plataforma web orientada a organizaciones que buscan fortalecer la cultura de ciberseguridad de sus colaboradores.

La plataforma nace como respuesta a la necesidad de mejorar la preparación de los empleados frente a amenazas digitales como **phishing, ingeniería social, malware, robo de credenciales y malas prácticas en el manejo de información**.

El proyecto busca centralizar los procesos de capacitación y concientización en ciberseguridad dentro de una organización, permitiendo gestionar usuarios, roles y contenidos educativos desde un mismo entorno.

Security Awareness Hub está diseñado para representar una solución aplicable a un entorno empresarial real, donde los administradores puedan gestionar la plataforma y los colaboradores puedan acceder a procesos de formación que les permitan identificar, prevenir y reportar posibles amenazas de seguridad.

La primera versión del proyecto estará enfocada en la construcción de un **MVP (Producto Mínimo Viable)** compuesto por las funcionalidades fundamentales de la plataforma:

- 🔐 Sistema de inicio de sesión.
- 🏢 Registro de empresas.
- 👤 Registro y gestión de usuarios.
- 🛡️ Gestión de roles y permisos.

Posteriormente, la plataforma podrá evolucionar con funcionalidades como cursos de capacitación, evaluaciones, reportes de phishing, estadísticas, seguimiento del progreso y generación de certificados.

> **Capacita · Concientiza · Protege**

## ☕ Versión Spring Boot (`backend/spring-boot`)

La migración a **Java 21 + Spring Boot 4** (API REST + pantallas en Java con Vaadin, estilos CSS en `frontend/` + MariaDB) reemplaza al backend PHP.

| Módulo | Qué permite |
|---|---|
| Cursos, evaluaciones, empresas, usuarios | CRUD con validación, roles y desactivación (sin borrado) |
| Estudiantes | **Solo el administrador de empresa** los crea, siempre en su propia empresa (cualquier otro rol recibe 403); contraseña cifrada con BCrypt; sin escribir contraseña: el sistema envía una temporal por correo y la persona crea la suya al primer ingreso |
| Carga masiva por CSV | El administrador del sistema registra administradores de empresa; cada uno recibe su contraseña temporal por correo y la cambia al primer ingreso |
| Asignaciones | Asignar cursos o evaluaciones; aviso por correo; el estudiante registra su avance; el administrador (o el de su empresa) califica las evaluaciones completadas de 0 a 100 |
| Reportes | Avance por curso, por empresa y por estudiante; resultados por evaluación (promedio, aprobados, reprobados) |

**Ejecutar** (XAMPP con MariaDB encendido):

```powershell
# 1. Base de datos: un solo script (MySQL 8, MariaDB 10.6+ o Workbench).
#    Crea la base, las tablas, llaves, índices y datos de prueba; las
#    contraseñas de los usuarios de prueba están en su encabezado.
#      database/security_awareness_hub.sql
# 2. Opcional, usuario propio de la app (para no usar root): descomenta la
#    sección 8 de ese mismo script y cambia la clave.
cd backend\spring-boot
copy .env.example .env                  # escribe DB_PASSWORD
.\mvnw.cmd clean test                   # 61 pruebas
.\mvnw.cmd spring-boot:run              # http://localhost:8080
```

**Probar en el celular:** el celular y el computador deben estar en la misma red Wi-Fi.
Busca la IP del computador con `ipconfig` (por ejemplo `192.168.1.20`), permite
Java en el Firewall de Windows (red privada) y abre `http://192.168.1.20:8080`
en el navegador del celular. Sin celular: en Chrome, `F12` → icono de dispositivo
(`Ctrl+Shift+M`) → ancho 360 px.

**Documentación:**
[reporte del 3 de diciembre](docs/reporte-2026-12-03.md) ·
[decisiones de la migración](docs/migracion-decisiones.md) ·
[API REST y pruebas](docs/evidencias/api/README.md) ·
[Sesión 6](docs/evidencias/sesion-6-persistencia.md) ·
[Sesión 8](docs/evidencias/sesion-8-correo-csv.md) ·
[hallazgos y riesgos](docs/calidad/hallazgos-y-riesgos.md) ·
[Lista de Chequeo 5](docs/lista-chequeo-5.md)

## 🗂️ Estructura del repositorio

```
backend/spring-boot/        Aplicación Java (Spring Boot): solo código Java
├── src/main/java/com/sah/
│   ├── config/             SecurityConfig, TemaAplicacion, DatosIniciales
│   ├── controller/api/     API REST (/api/**, HTTP Basic, Postman)
│   ├── views/              Pantallas en Java (Vaadin): UsuarioView, EstudianteView...
│   ├── service/            Reglas de negocio
│   ├── repository/  model/  dto/  exception/  notificacion/
└── src/test/               61 pruebas automáticas
frontend/                   Todo lo visual (Maven lo copia al compilar)
├── Interface_Administrador/css/sah.css   Tema y diseño responsive de las pantallas Java
└── Landing_Page/                   Página pública y contenido del curso (HTML + CSS)
database/                   security_awareness_hub.sql (script único)
docs/                       Decisiones, evidencias, calidad y lista de chequeo
```

Los CSS de `frontend/` son la **única fuente de estilos**: Maven los copia a la aplicación al compilar.

## 🕘 Versión PHP (retirada)

La primera versión del backend era MVC en PHP puro (`backend/Api`, `Controllers`, `Models`, `Core`) con páginas PHP en `frontend/`.
Se retiró el 2026-11-28 porque Spring Boot ya cubre todas sus funciones (ver D21 en [docs/migracion-decisiones.md](docs/migracion-decisiones.md)).
Su código sigue disponible en el historial de Git (commit `50104ee` y anteriores).
