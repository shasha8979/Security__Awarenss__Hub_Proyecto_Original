









-- ============================================================
-- SECURITY AWARENESS HUB (SAH) - SENA ADSO
-- Script ÚNICO de base de datos: crea la base, todas las tablas,
-- llaves primarias y foráneas, índices y datos de prueba.
-- ============================================================
--
-- Compatible con: MySQL 8.0, MariaDB 10.6 o superior y MySQL Workbench
-- (también funciona en el MariaDB 10.4 de XAMPP).
-- Solo usa sintaxis común a ambos motores: ENGINE=InnoDB,
-- utf8mb4 / utf8mb4_unicode_ci, sin funciones exclusivas de una versión.
--
-- Se puede ejecutar varias veces: DROP TABLE IF EXISTS borra las
-- tablas y las vuelve a crear. ATENCIÓN: se pierden los datos que
-- tuvieran (es un script de instalación, no de actualización).
--
-- Las tablas y columnas coinciden con las entidades JPA de
-- backend/spring-boot/src/main/java/com/sah/model
-- (Empresa, Usuario, Curso, Evaluacion, Asignacion), porque Spring Boot
-- arranca con spring.jpa.hibernate.ddl-auto=validate.
--
-- Cómo ejecutarlo:
--   * MySQL Workbench: File > Open SQL Script > este archivo > ⚡ (Execute all).
--   * phpMyAdmin (XAMPP): pestaña Importar > este archivo > Continuar.
--   * Consola:  mysql -u root -p < database/security_awareness_hub.sql
--     (XAMPP en PowerShell:
--      Get-Content database\security_awareness_hub.sql -Raw -Encoding UTF8 |
--        C:\xampp\mysql\bin\mysql.exe -u root)
--
-- Usuario propio de la aplicación (para no conectarse como root): sección 8
-- al final de este archivo. Viene comentada; descoméntala y cambia la clave.
-- ============================================================
--
-- USUARIOS DE PRUEBA (las contraseñas van cifradas con BCrypt; aquí
-- está la contraseña ORIGINAL de cada uno para poder iniciar sesión):
--
--   Correo                             Rol            Empresa                 Contraseña
--   ---------------------------------  -------------  ----------------------  ---------------
--   admin@sah.com                      admin          (ninguna)               Admin2026*
--   paula.rodriguez@empresademo.test   admin_empresa  Empresa Demo S.A.S.     Empresa2026*
--   jorge.herrera@andina.test          admin_empresa  Comercial Andina Ltda.  Empresa2026*
--   laura.martinez@empresademo.test    empleado       Empresa Demo S.A.S.     Estudiante2026*
--   carlos.ruiz@empresademo.test       empleado       Empresa Demo S.A.S.     Estudiante2026*
--   andrea.gomez@empresademo.test      empleado       Empresa Demo S.A.S.     Estudiante2026*  (INACTIVA: no puede entrar)
--   maria.lopez@andina.test            empleado       Comercial Andina Ltda.  Estudiante2026*
--
-- ROLES: el proyecto no tiene una tabla de roles (no existe entidad JPA
-- para ella). Los roles son los valores permitidos de la columna
-- usuarios.rol:
--   admin          -> Administrador del sistema
--   admin_empresa  -> Administrador de empresa (el ÚNICO que crea estudiantes)
--   empleado       -> Estudiante
-- ============================================================

CREATE DATABASE IF NOT EXISTS security_awareness_hub
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE security_awareness_hub;

-- Los textos de este archivo (tildes, ñ) se envían en UTF-8
SET NAMES utf8mb4;


-- ============================================================
-- 0. BORRAR TABLAS (en orden inverso a sus dependencias)
-- ============================================================
-- Se desactiva la revisión de llaves foráneas solo mientras se
-- borra, por si quedan tablas de una versión anterior que apunten
-- a estas. Se vuelve a activar justo después.

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS asignaciones;
-- Tablas del esquema PHP anterior. No tienen entidad JPA; se
-- eliminan para que la base coincida exactamente con las entidades.
DROP TABLE IF EXISTS opciones;
DROP TABLE IF EXISTS preguntas;
DROP TABLE IF EXISTS evaluaciones;
DROP TABLE IF EXISTS usuarios;
DROP TABLE IF EXISTS cursos;
DROP TABLE IF EXISTS empresas;

SET FOREIGN_KEY_CHECKS = 1;


-- ============================================================
-- 1. EMPRESAS (no depende de ninguna tabla)  -> entidad Empresa
-- ============================================================

CREATE TABLE empresas (
    id              INT          NOT NULL AUTO_INCREMENT,
    nombre          VARCHAR(150) NOT NULL,
    nit             VARCHAR(30)  NOT NULL,
    correo          VARCHAR(150) NOT NULL,
    telefono        VARCHAR(30)  NULL DEFAULT NULL,
    direccion       VARCHAR(200) NULL DEFAULT NULL,
    tipo            ENUM('privada', 'publica', 'mixta') NOT NULL DEFAULT 'privada',
    estado          ENUM('activo', 'inactivo')          NOT NULL DEFAULT 'activo',
    fecha_registro  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_empresas PRIMARY KEY (id),
    CONSTRAINT uq_empresas_nit UNIQUE (nit),
    INDEX idx_empresas_estado (estado)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- 2. CURSOS (no depende de ninguna tabla)  -> entidad Curso
-- ============================================================

CREATE TABLE cursos (
    id                     INT          NOT NULL AUTO_INCREMENT,
    titulo                 VARCHAR(150) NOT NULL,
    descripcion            TEXT         NOT NULL,
    nivel_dificultad       ENUM('basico', 'intermedio', 'avanzado') NOT NULL DEFAULT 'basico',
    duracion               INT          NOT NULL,
    numero_modulos         INT          NOT NULL DEFAULT 1,
    porcentaje_aprobacion  INT          NOT NULL DEFAULT 70,
    estado                 ENUM('activo', 'inactivo') NOT NULL DEFAULT 'activo',
    fecha_creacion         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_cursos PRIMARY KEY (id),
    INDEX idx_cursos_estado (estado)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- 3. USUARIOS (depende de empresas)  -> entidad Usuario
-- ============================================================
-- empresa_id es NULL solo para el administrador del sistema.
-- debe_cambiar_clave = 1 mientras la cuenta tenga la contraseña temporal
-- que llegó por correo (cuentas creadas sin contraseña o por CSV): al
-- ingresar, la plataforma obliga a crear una personal. Los usuarios de
-- prueba de este script tienen 0 porque su contraseña ya es conocida.

CREATE TABLE usuarios (
    id              INT          NOT NULL AUTO_INCREMENT,
    nombres         VARCHAR(100) NOT NULL,
    apellidos       VARCHAR(100) NOT NULL,
    empresa_id      INT          NULL DEFAULT NULL,
    correo          VARCHAR(150) NOT NULL,
    password        VARCHAR(255) NOT NULL,
    rol             ENUM('admin', 'admin_empresa', 'empleado') NOT NULL DEFAULT 'empleado',
    estado          ENUM('activo', 'inactivo')                 NOT NULL DEFAULT 'activo',
    debe_cambiar_clave BOOLEAN   NOT NULL DEFAULT FALSE,
    fecha_registro  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_usuarios PRIMARY KEY (id),
    CONSTRAINT uq_usuarios_correo UNIQUE (correo),
    INDEX idx_usuarios_empresa_rol (empresa_id, rol),
    INDEX idx_usuarios_rol_estado (rol, estado),

    CONSTRAINT fk_usuarios_empresa
        FOREIGN KEY (empresa_id) REFERENCES empresas (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- 4. EVALUACIONES (depende de cursos)  -> entidad Evaluacion
-- ============================================================

CREATE TABLE evaluaciones (
    id                     INT          NOT NULL AUTO_INCREMENT,
    curso_id               INT          NOT NULL,
    titulo                 VARCHAR(150) NOT NULL,
    descripcion            TEXT         NOT NULL,
    porcentaje_aprobacion  INT          NOT NULL DEFAULT 70,
    estado                 ENUM('activo', 'inactivo') NOT NULL DEFAULT 'activo',
    fecha_creacion         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_evaluaciones PRIMARY KEY (id),
    INDEX idx_evaluaciones_curso (curso_id),

    CONSTRAINT fk_evaluaciones_curso
        FOREIGN KEY (curso_id) REFERENCES cursos (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- 5. ASIGNACIONES (depende de usuarios, cursos y evaluaciones)
--    -> entidad Asignacion
-- ============================================================
-- Reglas que también garantiza la base de datos:
-- * Tipo 'curso' lleva curso_id y no evaluacion_id; tipo
--   'evaluacion' lo contrario (CHECK).
-- * Un estudiante no puede tener dos veces el mismo curso ni la misma
--   evaluación (UNIQUE; los NULL no cuentan como repetidos).
-- * No se borra un usuario, curso o evaluación con asignaciones
--   (RESTRICT): se desactivan en su lugar.
-- * calificacion (0 a 100) solo existe en evaluaciones completadas
--   (CHECK). Aprueba quien alcanza el porcentaje_aprobacion de la
--   evaluación. La registra el administrador o el administrador de la
--   empresa del estudiante, nunca el propio estudiante.
--
-- Compatibilidad: MySQL 8 no permite acciones ON UPDATE / ON DELETE
-- en columnas que usa un CHECK (error 3823). Por eso las llaves de
-- curso_id y evaluacion_id no declaran acciones: el comportamiento por
-- defecto en ambos motores ya es RESTRICT (no deja borrar ni cambiar
-- el id referenciado).

CREATE TABLE asignaciones (
    id                INT      NOT NULL AUTO_INCREMENT,
    usuario_id        INT      NOT NULL,
    curso_id          INT      NULL DEFAULT NULL,
    evaluacion_id     INT      NULL DEFAULT NULL,
    tipo              ENUM('curso', 'evaluacion')                  NOT NULL,
    fecha_asignacion  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    estado            ENUM('pendiente', 'progreso', 'completado')  NOT NULL DEFAULT 'pendiente',
    calificacion      INT      NULL DEFAULT NULL,

    CONSTRAINT pk_asignaciones PRIMARY KEY (id),
    CONSTRAINT uq_asignaciones_usuario_curso      UNIQUE (usuario_id, curso_id),
    CONSTRAINT uq_asignaciones_usuario_evaluacion UNIQUE (usuario_id, evaluacion_id),
    INDEX idx_asignaciones_curso (curso_id),
    INDEX idx_asignaciones_evaluacion (evaluacion_id),
    INDEX idx_asignaciones_estado (estado),

    CONSTRAINT fk_asignaciones_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,
    CONSTRAINT fk_asignaciones_curso
        FOREIGN KEY (curso_id) REFERENCES cursos (id),
    CONSTRAINT fk_asignaciones_evaluacion
        FOREIGN KEY (evaluacion_id) REFERENCES evaluaciones (id),

    CONSTRAINT chk_asignaciones_tipo CHECK (
        (tipo = 'curso' AND curso_id IS NOT NULL AND evaluacion_id IS NULL)
        OR
        (tipo = 'evaluacion' AND evaluacion_id IS NOT NULL AND curso_id IS NULL)
    ),
    CONSTRAINT chk_asignaciones_calificacion CHECK (
        calificacion IS NULL
        OR (tipo = 'evaluacion' AND estado = 'completado'
            AND calificacion BETWEEN 0 AND 100)
    )
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- 6. DATOS DE PRUEBA
-- ============================================================
-- Ids explícitos para que las llaves foráneas sean predecibles.
-- (AUTO_INCREMENT continúa después del id más alto insertado.)

-- 6.1 Empresas
INSERT INTO empresas (id, nombre, nit, correo, telefono, direccion, tipo, estado) VALUES
    (1, 'Empresa Demo S.A.S.',    '900123456-7', 'contacto@empresademo.test', '6015551234', 'Calle 100 # 15-20, Bogotá',      'privada', 'activo'),
    (2, 'Comercial Andina Ltda.', '800987654-3', 'contacto@andina.test',      '6045559876', 'Carrera 43A # 1-50, Medellín',   'mixta',   'activo');

-- 6.2 Usuarios (contraseñas originales en la tabla del encabezado)
--     Admin2026*       -> $2a$10$WcVcqxridc7vBMCcRHunu.7pPhbmjW15L3vf8pRKJa7wGDlo8s9Uq
--     Empresa2026*     -> $2a$10$EY6/U9ynf9ReECYmXgskIOzdGTd4Mh1ys7eLivOObAX4G.IpAFJIK
--     Estudiante2026*  -> $2a$10$K/hObfD6Ns/S/8.V/o74nObmI9aB6G4i89k9Om2OFzZf1HAnqJjym
INSERT INTO usuarios (id, nombres, apellidos, empresa_id, correo, password, rol, estado) VALUES
    -- Administrador del sistema (sin empresa)
    (1, 'Administrador', 'SAH',       NULL, 'admin@sah.com',
        '$2a$10$WcVcqxridc7vBMCcRHunu.7pPhbmjW15L3vf8pRKJa7wGDlo8s9Uq', 'admin', 'activo'),
    -- Administradores de empresa (uno por empresa)
    (2, 'Paula',         'Rodríguez', 1,    'paula.rodriguez@empresademo.test',
        '$2a$10$EY6/U9ynf9ReECYmXgskIOzdGTd4Mh1ys7eLivOObAX4G.IpAFJIK', 'admin_empresa', 'activo'),
    (3, 'Jorge',         'Herrera',   2,    'jorge.herrera@andina.test',
        '$2a$10$EY6/U9ynf9ReECYmXgskIOzdGTd4Mh1ys7eLivOObAX4G.IpAFJIK', 'admin_empresa', 'activo'),
    -- Estudiantes (rol interno 'empleado')
    (4, 'Laura',         'Martínez',  1,    'laura.martinez@empresademo.test',
        '$2a$10$K/hObfD6Ns/S/8.V/o74nObmI9aB6G4i89k9Om2OFzZf1HAnqJjym', 'empleado', 'activo'),
    (5, 'Carlos',        'Ruiz',      1,    'carlos.ruiz@empresademo.test',
        '$2a$10$K/hObfD6Ns/S/8.V/o74nObmI9aB6G4i89k9Om2OFzZf1HAnqJjym', 'empleado', 'activo'),
    (6, 'Andrea',        'Gómez',     1,    'andrea.gomez@empresademo.test',
        '$2a$10$K/hObfD6Ns/S/8.V/o74nObmI9aB6G4i89k9Om2OFzZf1HAnqJjym', 'empleado', 'inactivo'),
    (7, 'María',         'López',     2,    'maria.lopez@andina.test',
        '$2a$10$K/hObfD6Ns/S/8.V/o74nObmI9aB6G4i89k9Om2OFzZf1HAnqJjym', 'empleado', 'activo');

-- 6.3 Cursos
INSERT INTO cursos (id, titulo, descripcion, nivel_dificultad, duracion, numero_modulos, porcentaje_aprobacion, estado) VALUES
    (1, 'Fundamentos de Ciberseguridad',
        'Introducción a los conceptos básicos de seguridad digital.',
        'basico', 5, 5, 70, 'activo'),
    (2, 'Seguridad de Contraseñas',
        'Aprende a crear, gestionar y proteger contraseñas seguras para evitar accesos no autorizados.',
        'basico', 4, 4, 70, 'activo'),
    (3, 'Phishing e Ingeniería Social',
        'Reconoce correos, mensajes y llamadas fraudulentas y aprende a reportarlos.',
        'intermedio', 6, 4, 75, 'activo');

-- 6.4 Evaluaciones
INSERT INTO evaluaciones (id, curso_id, titulo, descripcion, porcentaje_aprobacion, estado) VALUES
    (1, 1, 'Evaluación: Fundamentos de Ciberseguridad',
        'Preguntas sobre los conceptos básicos del curso.', 70, 'activo'),
    (2, 2, 'Evaluación: Seguridad de Contraseñas',
        'Comprueba que sabes crear y proteger contraseñas seguras.', 70, 'activo');

-- 6.5 Asignaciones (solo a estudiantes)
-- Calificaciones de ejemplo (las dos evaluaciones exigen 70):
--   6: Carlos, 85 -> aprobada      7: María, 60 -> reprobada
--   8: Laura completó la evaluación y espera nota (botón "Calificar")
INSERT INTO asignaciones (id, usuario_id, curso_id, evaluacion_id, tipo, estado, calificacion) VALUES
    (1, 4, 1,    NULL, 'curso',      'completado', NULL),
    (2, 4, NULL, 1,    'evaluacion', 'progreso',   NULL),
    (3, 5, 1,    NULL, 'curso',      'progreso',   NULL),
    (4, 5, 2,    NULL, 'curso',      'pendiente',  NULL),
    (5, 7, 3,    NULL, 'curso',      'pendiente',  NULL),
    (6, 5, NULL, 1,    'evaluacion', 'completado', 85),
    (7, 7, NULL, 2,    'evaluacion', 'completado', 60),
    (8, 4, NULL, 2,    'evaluacion', 'completado', NULL);


-- ============================================================
-- 7. VERIFICACIÓN (cantidad de filas por tabla)
-- ============================================================

SELECT 'empresas' AS tabla, COUNT(*) AS filas FROM empresas
UNION ALL SELECT 'usuarios',     COUNT(*) FROM usuarios
UNION ALL SELECT 'cursos',       COUNT(*) FROM cursos
UNION ALL SELECT 'evaluaciones', COUNT(*) FROM evaluaciones
UNION ALL SELECT 'asignaciones', COUNT(*) FROM asignaciones;


-- ============================================================
-- 8. USUARIO PROPIO DE LA APLICACIÓN (opcional, recomendado)
-- ============================================================
-- La aplicación Spring Boot no debería conectarse como root. El usuario
-- sah_app solo puede leer y modificar datos de security_awareness_hub:
-- no puede crear, alterar ni borrar tablas, ni tocar otras bases.
--
-- Está comentado para que el script no cree una cuenta con una clave de
-- ejemplo. Para usarlo:
--   1. Quita los "-- " de las tres instrucciones de abajo.
--   2. Cambia 'CAMBIA_ESTA_CLAVE' por una clave segura.
--   3. Ejecuta el script como root (Workbench, phpMyAdmin o consola).
--   4. En backend/spring-boot/.env escribe DB_USER=sah_app y la misma
--      clave en DB_PASSWORD (.env no se sube a Git).
-- Se puede ejecutar varias veces sin error (IF NOT EXISTS).
--
-- CREATE USER IF NOT EXISTS 'sah_app'@'localhost' IDENTIFIED BY 'CAMBIA_ESTA_CLAVE';
-- GRANT SELECT, INSERT, UPDATE, DELETE ON security_awareness_hub.* TO 'sah_app'@'localhost';
-- FLUSH PRIVILEGES;
