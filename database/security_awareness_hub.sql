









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
-- (Empresa, Usuario, Curso, Evaluacion, Asignacion, Pregunta, Opcion,
-- Modulo, Leccion, LeccionCompletada, IntentoEvaluacion), porque Spring Boot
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

-- Modo estricto (el que trae MySQL 8 por defecto). El my.ini de XAMPP lo
-- desactiva y entonces MariaDB, en lugar de rechazar un dato inválido, lo
-- recorta o lo deja vacío sin avisar. Solo afecta a esta sesión.
SET SESSION sql_mode = 'STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';


-- ============================================================
-- 0. BORRAR TABLAS (en orden inverso a sus dependencias)
-- ============================================================
-- Se desactiva la revisión de llaves foráneas solo mientras se
-- borra, por si quedan tablas de una versión anterior que apunten
-- a estas. Se vuelve a activar justo después.

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS compras_plan;
DROP TABLE IF EXISTS planes;
DROP TABLE IF EXISTS intentos_evaluacion;
DROP TABLE IF EXISTS lecciones_completadas;
DROP TABLE IF EXISTS lecciones;
DROP TABLE IF EXISTS modulos;
DROP TABLE IF EXISTS asignaciones;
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
-- 5A. PREGUNTAS (depende de evaluaciones)  -> entidad Pregunta
-- ============================================================

CREATE TABLE preguntas (
    id              INT       NOT NULL AUTO_INCREMENT,
    evaluacion_id   INT       NOT NULL,
    enunciado       TEXT      NOT NULL,
    orden           INT       NOT NULL DEFAULT 1,
    fecha_creacion  DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_preguntas PRIMARY KEY (id),
    CONSTRAINT uq_preguntas_evaluacion_orden UNIQUE (evaluacion_id, orden),
    INDEX idx_preguntas_evaluacion (evaluacion_id),

    CONSTRAINT fk_preguntas_evaluacion
        FOREIGN KEY (evaluacion_id) REFERENCES evaluaciones (id)
        ON DELETE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- 5B. OPCIONES (depende de preguntas)  -> entidad Opcion
-- ============================================================

CREATE TABLE opciones (
    id           INT          NOT NULL AUTO_INCREMENT,
    pregunta_id  INT          NOT NULL,
    texto        VARCHAR(255) NOT NULL,
    es_correcta  TINYINT(1)   NOT NULL DEFAULT 0,
    orden        INT          NOT NULL DEFAULT 1,

    CONSTRAINT pk_opciones PRIMARY KEY (id),
    CONSTRAINT uq_opciones_pregunta_orden UNIQUE (pregunta_id, orden),
    INDEX idx_opciones_pregunta (pregunta_id),

    CONSTRAINT fk_opciones_pregunta
        FOREIGN KEY (pregunta_id) REFERENCES preguntas (id)
        ON DELETE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- 5C. MODULOS DE UN CURSO (depende de cursos)  -> entidad Modulo
-- ============================================================

CREATE TABLE modulos (
    id           INT          NOT NULL AUTO_INCREMENT,
    curso_id     INT          NOT NULL,
    titulo       VARCHAR(150) NOT NULL,
    descripcion  TEXT         NOT NULL,
    orden        INT          NOT NULL,

    CONSTRAINT pk_modulos PRIMARY KEY (id),
    CONSTRAINT uq_modulos_curso_orden UNIQUE (curso_id, orden),
    INDEX idx_modulos_curso (curso_id),

    CONSTRAINT fk_modulos_curso
        FOREIGN KEY (curso_id) REFERENCES cursos (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- 5D. LECCIONES DE UN MODULO (depende de modulos)  -> entidad Leccion
-- ============================================================
-- Formato de lecciones.contenido (la aplicacion lo muestra con
-- th:text, asi que no se interpreta HTML):
--   * Los bloques se separan con una linea en blanco.
--   * "# Texto" subtitulo, "- Texto" lista, "> Texto" recuadro
--     "Recuerda", "! Texto" recuadro de ejemplo; lo demas es parrafo.

CREATE TABLE lecciones (
    id         INT          NOT NULL AUTO_INCREMENT,
    modulo_id  INT          NOT NULL,
    titulo     VARCHAR(150) NOT NULL,
    contenido  TEXT         NOT NULL,
    minutos    INT          NOT NULL DEFAULT 5,
    orden      INT          NOT NULL,

    CONSTRAINT pk_lecciones PRIMARY KEY (id),
    CONSTRAINT uq_lecciones_modulo_orden UNIQUE (modulo_id, orden),
    INDEX idx_lecciones_modulo (modulo_id),

    CONSTRAINT fk_lecciones_modulo
        FOREIGN KEY (modulo_id) REFERENCES modulos (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- 5E. LECCIONES COMPLETADAS (progreso del estudiante)
--     -> entidad LeccionCompletada
-- ============================================================

CREATE TABLE lecciones_completadas (
    id          INT      NOT NULL AUTO_INCREMENT,
    usuario_id  INT      NOT NULL,
    leccion_id  INT      NOT NULL,
    fecha       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_lecciones_completadas PRIMARY KEY (id),
    CONSTRAINT uq_lecc_completadas UNIQUE (usuario_id, leccion_id),

    CONSTRAINT fk_lecc_completadas_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,
    CONSTRAINT fk_lecc_completadas_leccion
        FOREIGN KEY (leccion_id) REFERENCES lecciones (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- 5F. INTENTOS DE EVALUACION (calificacion automatica)
--     -> entidad IntentoEvaluacion
-- ============================================================

CREATE TABLE intentos_evaluacion (
    id             INT        NOT NULL AUTO_INCREMENT,
    usuario_id     INT        NOT NULL,
    evaluacion_id  INT        NOT NULL,
    correctas      INT        NOT NULL,
    total          INT        NOT NULL,
    puntaje        INT        NOT NULL,
    aprobado       TINYINT(1) NOT NULL,
    fecha          DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_intentos_evaluacion PRIMARY KEY (id),
    INDEX idx_intentos_usuario_eval (usuario_id, evaluacion_id),

    CONSTRAINT fk_intentos_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,
    CONSTRAINT fk_intentos_evaluacion
        FOREIGN KEY (evaluacion_id) REFERENCES evaluaciones (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,

    CONSTRAINT chk_intentos_puntaje CHECK (puntaje BETWEEN 0 AND 100)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- PLANES DE CAPACITACIÓN  -> entidad Plan
-- ============================================================
-- Lo que la empresa puede adquirir. max_estudiantes NULL = ilimitado.

CREATE TABLE planes (
    id               INT           NOT NULL AUTO_INCREMENT,
    nombre           VARCHAR(60)   NOT NULL,
    descripcion      VARCHAR(255)  NOT NULL,
    max_estudiantes  INT           NULL DEFAULT NULL,
    duracion_meses   INT           NOT NULL,
    precio           DECIMAL(12,2) NOT NULL,
    estado           ENUM('activo', 'inactivo') NOT NULL DEFAULT 'activo',

    CONSTRAINT pk_planes PRIMARY KEY (id),
    CONSTRAINT uq_planes_nombre UNIQUE (nombre),
    CONSTRAINT chk_planes_valores CHECK (
        precio >= 0
        AND duracion_meses > 0
        AND (max_estudiantes IS NULL OR max_estudiantes > 0)
    )
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- ============================================================
-- PLANES ASIGNADOS A LAS EMPRESAS (depende de empresas, planes y usuarios)
--    -> entidad CompraPlan
-- ============================================================
-- La empresa elige el plan en el formulario público de contacto y paga
-- por fuera de la plataforma. El administrador de SAH (usuario_id)
-- registra aquí el plan desde la página Empresas. La plataforma no
-- recibe pagos ni guarda datos de tarjetas.
-- valor guarda el precio del momento: si el plan cambia de precio, el
-- registro conserva lo que se acordó.

CREATE TABLE compras_plan (
    id                INT           NOT NULL AUTO_INCREMENT,
    empresa_id        INT           NOT NULL,
    plan_id           INT           NOT NULL,
    usuario_id        INT           NOT NULL,
    valor             DECIMAL(12,2) NOT NULL,
    fecha_compra      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    vigente_hasta     DATE          NOT NULL,

    CONSTRAINT pk_compras_plan PRIMARY KEY (id),
    INDEX idx_compras_empresa_fecha (empresa_id, fecha_compra),

    CONSTRAINT fk_compras_empresa
        FOREIGN KEY (empresa_id) REFERENCES empresas (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,
    CONSTRAINT fk_compras_plan
        FOREIGN KEY (plan_id) REFERENCES planes (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,
    CONSTRAINT fk_compras_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,

    CONSTRAINT chk_compras_valor CHECK (valor >= 0)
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
    -- Curso con ruta de aprendizaje: sus módulos, lecciones y
    -- evaluación se cargan en la sección 6.6.1
    (3, 'Phishing: detecta, evita y reporta',
        'Ruta de aprendizaje completa sobre phishing: cómo funcionan los engaños por correo, SMS y llamada, las señales para reconocerlos, casos prácticos y qué hacer si recibes uno o ya caíste. Termina con una evaluación calificada.',
        'basico', 2, 4, 80, 'activo');

-- 6.4 Evaluaciones
INSERT INTO evaluaciones (id, curso_id, titulo, descripcion, porcentaje_aprobacion, estado) VALUES
    (1, 1, 'Evaluación: Fundamentos de Ciberseguridad',
        'Preguntas sobre los conceptos básicos del curso.', 70, 'activo'),
    (2, 2, 'Evaluación: Seguridad de Contraseñas',
        'Comprueba que sabes crear y proteger contraseñas seguras.', 70, 'activo');

-- 6.5 Asignaciones (solo a estudiantes)
-- El estado de cada una coincide con el avance de ejemplo de la sección
-- 6.8 (lecciones vistas e intentos de evaluación; las dos exigen 70):
--   1: Laura vio todo el curso y aprobó la evaluación final -> completado
--   2: Laura presentó la evaluación y sacó 50              -> progreso
--   3: Carlos vio 3 lecciones del curso                     -> progreso
--   6: Carlos sacó 85 -> aprobada      7: María sacó 60 -> reprobada (progreso)
--   8: Laura sacó 80 -> aprobada
INSERT INTO asignaciones (id, usuario_id, curso_id, evaluacion_id, tipo, estado, calificacion) VALUES
    (1, 4, 1,    NULL, 'curso',      'completado', NULL),
    (2, 4, NULL, 1,    'evaluacion', 'progreso',   NULL),
    (3, 5, 1,    NULL, 'curso',      'progreso',   NULL),
    (4, 5, 2,    NULL, 'curso',      'pendiente',  NULL),
    (5, 7, 3,    NULL, 'curso',      'pendiente',  NULL),
    (6, 5, NULL, 1,    'evaluacion', 'completado', 85),
    (7, 7, NULL, 2,    'evaluacion', 'progreso',   NULL),
    (8, 4, NULL, 2,    'evaluacion', 'completado', 80);


-- ============================================================
-- 6.6 CONTENIDO DE LAS RUTAS DE APRENDIZAJE
-- ============================================================
-- Antes eran database/migracion_002 y migracion_003. Cada bloque
-- busca su curso por título: si el curso no existe, no inserta nada.
-- El curso de Phishing ya viene en 6.3 (id 3); su INSERT de abajo no
-- lo duplica (WHERE NOT EXISTS).

-- 6.6.1 RUTA "PHISHING: DETECTA, EVITA Y REPORTA"
-- ============================================================

INSERT INTO cursos (titulo, descripcion, nivel_dificultad, duracion,
                    numero_modulos, porcentaje_aprobacion, estado)
SELECT 'Phishing: detecta, evita y reporta',
       'Ruta de aprendizaje completa sobre phishing: cómo funcionan los engaños por correo, SMS y llamada, las señales para reconocerlos, casos prácticos y qué hacer si recibes uno o ya caíste. Termina con una evaluación calificada.',
       'basico', 2, 4, 80, 'activo'
WHERE NOT EXISTS (SELECT 1 FROM cursos WHERE titulo = 'Phishing: detecta, evita y reporta');

SET @curso := (SELECT id FROM cursos WHERE titulo = 'Phishing: detecta, evita y reporta');

-- ---------- Modulos ----------

INSERT IGNORE INTO modulos (curso_id, titulo, descripcion, orden) VALUES
(@curso, 'Entender el phishing',
 'Qué es el phishing, por qué funciona y las formas que adopta: correo, SMS, llamadas y mensajes dirigidos.', 1),
(@curso, 'Señales de alerta',
 'Cómo revisar remitentes, enlaces y adjuntos, y cómo reconocer las presiones emocionales que usan los atacantes.', 2),
(@curso, 'Casos prácticos',
 'Tres mensajes basados en ataques reales para practicar el análisis paso a paso.', 3),
(@curso, 'Actuar y protegerse',
 'Cómo reportar un intento, qué hacer en los primeros minutos si ya caíste y los hábitos que te protegen cada día.', 4);

SET @m1 := (SELECT id FROM modulos WHERE curso_id = @curso AND orden = 1);
SET @m2 := (SELECT id FROM modulos WHERE curso_id = @curso AND orden = 2);
SET @m3 := (SELECT id FROM modulos WHERE curso_id = @curso AND orden = 3);
SET @m4 := (SELECT id FROM modulos WHERE curso_id = @curso AND orden = 4);

-- ---------- Modulo 1: Entender el phishing ----------

INSERT IGNORE INTO lecciones (modulo_id, titulo, contenido, minutos, orden) VALUES
(@m1, 'El anzuelo: cómo funciona un ataque',
'El phishing es un engaño en el que alguien se hace pasar por una persona o una organización de confianza para que hagas algo que lo beneficia: entregar tu contraseña, abrir un archivo infectado, hacer un pago o compartir información de la empresa.

El nombre viene de "fishing" (pescar): el atacante lanza un anzuelo a muchas personas y espera que alguien muerda. No necesita vulnerar sistemas complejos; le basta con que una sola persona confíe en el mensaje equivocado.

# Las cuatro etapas de un ataque

- Preparación: el atacante elige a quién suplantar (un banco, el área de TI, un proveedor, tu jefe) e investiga datos públicos de la empresa.
- Contacto: envía el mensaje por correo, SMS, WhatsApp, redes sociales o una llamada.
- Gancho: el mensaje te pide actuar rápido: hacer clic, descargar, responder o pagar.
- Cosecha: con lo que obtiene entra a cuentas, instala malware, roba dinero o usa tu acceso para atacar a otros.

# Por qué funciona

Los filtros de correo detienen la mayoría de los mensajes masivos, pero ninguno es perfecto. El phishing apunta a las personas, no a las máquinas: aprovecha la confianza, la prisa, el miedo y la curiosidad. Por eso la mejor defensa es un equipo que sabe reconocerlo.

> El objetivo del atacante casi siempre es una de tres cosas: tus credenciales, que ejecutes algo en tu equipo o que muevas dinero. Si un mensaje te pide cualquiera de ellas, detente y verifica.', 6, 1),

(@m1, 'Tipos de phishing',
'El phishing no llega solo por correo. Conocer sus variantes te ayuda a reconocerlo en cualquier canal.

# Phishing masivo por correo

Mensajes genéricos enviados a miles de personas: "Tu cuenta será suspendida", "Tienes un paquete retenido". Suelen tener saludos impersonales como "Estimado cliente".

# Spear phishing (dirigido)

El atacante investiga a una persona o área concreta y escribe un mensaje a su medida: usa tu nombre, tu cargo, un proyecto real o el nombre de un compañero. Es mucho más convincente y más peligroso.

# Fraude del CEO o BEC

Suplantación de un directivo o de un proveedor para pedir una transferencia urgente, un cambio de cuenta bancaria o la compra de tarjetas de regalo. Muchas veces no tiene enlaces ni adjuntos: solo una orden con prisa.

# Smishing (SMS y mensajería)

El mismo engaño por SMS o WhatsApp: "Tu pedido no pudo entregarse, paga el envío aquí". En el celular es más difícil ver la dirección real de un enlace.

# Vishing (llamadas)

Una llamada de alguien que dice ser del banco, de soporte técnico o de la DIAN. Suele pedir que le dictes un código que te llegó por SMS o que instales un programa de "asistencia remota".

> Ninguna entidad seria te pedirá por correo, SMS o llamada tu contraseña ni los códigos de verificación que recibes. Quien los pide, está intentando entrar a tu cuenta.', 7, 2);

-- ---------- Modulo 2: Señales de alerta ----------

INSERT IGNORE INTO lecciones (modulo_id, titulo, contenido, minutos, orden) VALUES
(@m2, 'Revisa el remitente y los enlaces',
'Antes de hacer clic o responder, dedica diez segundos a revisar de dónde viene el mensaje y a dónde te lleva.

# El remitente

El nombre que ves ("Soporte TI", "Bancolombia") lo puede escribir cualquiera. Lo que importa es la dirección completa y, sobre todo, el dominio: la parte después de la @.

- Dominios parecidos: soporte@micr0soft.com (un cero en lugar de una o), notificaciones@bancolombia-seguro.co.
- Subdominios engañosos: banco.com.verificacion-cuentas.net pertenece a verificacion-cuentas.net, no al banco.
- Cuentas gratuitas: un "gerente" o "proveedor" que escribe desde un Gmail u Outlook personal.
- Respuesta desviada: el campo "Responder a" apunta a una dirección distinta del remitente.

# Los enlaces

El texto de un enlace puede decir una cosa y llevar a otra. En el computador, pasa el cursor sobre el enlace sin hacer clic y mira la dirección real que aparece abajo. En el celular, mantén presionado el enlace para verla.

- Lee el dominio de derecha a izquierda desde la primera barra "/": ese es el sitio real.
- Desconfía de acortadores (bit.ly y similares) en mensajes que te piden iniciar sesión.
- El candado (HTTPS) solo indica que la conexión está cifrada; los sitios falsos también lo tienen.

! De: "Soporte Microsoft 365" <alertas@m1crosoft-support.com>
! Asunto: Su buzón alcanzó el límite de almacenamiento
! Haga clic en "Ampliar buzón" para evitar perder sus correos.
! (El botón lleva a: http://office365-login.verify-account.co/)

> Si tienes dudas, no uses el enlace del mensaje: escribe tú mismo la dirección oficial en el navegador o entra desde la aplicación que usas siempre.', 8, 1),

(@m2, 'Urgencia, miedo y premios: la ingeniería social',
'La ingeniería social es el arte de manipular a las personas para que se salten sus propias precauciones. El phishing casi siempre usa uno o varios de estos detonantes emocionales.

- Urgencia: "Su cuenta se bloqueará en 2 horas", "Necesito esto antes del mediodía".
- Miedo: "Detectamos un acceso sospechoso", "Tiene una multa pendiente", "Proceso legal en su contra".
- Autoridad: el mensaje parece venir de un directivo, del área de TI, de un banco o de una entidad del gobierno.
- Recompensa: "Ganó un bono", "Reembolso disponible", "Gift card de regalo por la encuesta".
- Curiosidad: "Mira las fotos del evento", "Lista de salarios 2026", "Documento compartido contigo".
- Confidencialidad: "No comentes esto con nadie todavía", algo que impide que verifiques con otros.

# La regla de la pausa

Cuando un mensaje te genera una emoción fuerte y a la vez te pide actuar ya, esa combinación es la señal de alerta más confiable. Los procesos legítimos casi nunca dependen de que hagas clic en los próximos cinco minutos.

> Prisa + emoción + petición inusual = detente y verifica por otro canal.', 6, 2),

(@m2, 'Adjuntos y formularios peligrosos',
'Un archivo adjunto o un formulario falso pueden ser tan peligrosos como un enlace.

# Adjuntos de riesgo

- Archivos ejecutables o comprimidos inesperados: .exe, .zip, .rar, .iso, .js.
- Documentos de Office que piden "Habilitar contenido" o "Habilitar macros" para verse bien. Una factura no necesita macros.
- Archivos con doble extensión: factura.pdf.exe.
- Archivos HTML adjuntos que al abrirse muestran una página de inicio de sesión.

# Formularios y páginas de inicio de sesión falsos

Muchos ataques te llevan a una copia exacta de la página de Microsoft 365, Google o tu banco. Todo se ve igual, excepto la dirección en la barra del navegador.

- Revisa la dirección antes de escribir tu contraseña, siempre.
- Desconfía si después de escribir la contraseña la página "falla" y te pide repetirla, o te redirige a la página real sin más.
- Ningún formulario legítimo te pedirá el número completo de tu tarjeta junto con el código de seguridad para "verificar tu identidad".

> Si abriste un adjunto y te pidió habilitar macros, no lo hagas. Si ya lo hiciste, desconecta el equipo de la red y avisa al área de TI de inmediato.', 6, 3);

-- ---------- Modulo 3: Casos practicos ----------

INSERT IGNORE INTO lecciones (modulo_id, titulo, contenido, minutos, orden) VALUES
(@m3, 'Caso 1: la factura pendiente',
'Lee el mensaje y busca las señales antes de ver el análisis.

! De: "Facturación Proveedor" <facturacion@suministros-andinos.com.co-pagos.net>
! Asunto: URGENTE - Factura vencida No. 48213
! Buen día, adjuntamos la factura vencida. Si no se paga hoy se suspenderá el servicio y se generarán intereses.
! Adjunto: Factura_48213.zip

# Análisis

- Remitente: el dominio real es co-pagos.net, no el del proveedor. El nombre visible no prueba nada.
- Urgencia y miedo: "URGENTE", "se suspenderá", "intereses".
- Adjunto comprimido: una factura normal llega en PDF, no en .zip.
- Saludo genérico: no menciona tu nombre ni un contrato o pedido concreto.

# Qué hacer

No abras el adjunto. Busca el contacto del proveedor en tus registros (no en el correo) y confirma si existe esa factura. Reporta el mensaje como phishing.

> Un proveedor real no cambia de dominio de un día para otro. Si la dirección no coincide con la de correos anteriores, sospecha.', 6, 1),

(@m3, 'Caso 2: el mensaje del gerente',
'Este tipo de ataque, el fraude del CEO, causa algunas de las pérdidas más grandes porque no tiene enlaces ni archivos que un filtro pueda detectar.

! De: "Carlos Restrepo - Gerente General" <carlos.restrepo.gerencia@gmail.com>
! Asunto: Tarea confidencial
! Hola, ¿estás en la oficina? Necesito que me ayudes con un pago a un proveedor nuevo antes de las 12. Estoy en reunión y no puedo hablar. No lo comentes todavía, es una negociación delicada. Te paso los datos de la cuenta.

# Análisis

- Cuenta personal: un gerente no da órdenes de pago desde un Gmail.
- Autoridad: usa el nombre y el cargo de un directivo real (los obtienen de LinkedIn o de la web de la empresa).
- Urgencia y confidencialidad: "antes de las 12", "no puedo hablar", "no lo comentes".
- Petición fuera del proceso: un pago a un proveedor nuevo sin pasar por los controles habituales.

# Qué hacer

Verifica por un canal distinto: llama al gerente al número que ya conoces o pregúntale a su asistente. Nunca uses los datos de contacto que vienen en el propio mensaje. Sigue siempre el proceso formal de pagos, aunque la petición parezca venir de arriba.

> Ningún directivo legítimo se molestará porque verifiques una orden de pago. Un atacante, en cambio, insistirá en que no lo hagas.', 6, 2),

(@m3, 'Caso 3: el código por SMS',
'Los atacantes que ya tienen tu contraseña necesitan el segundo factor para entrar. Por eso intentan que se lo entregues tú.

! SMS: Banco: detectamos una compra de $1.850.000 en su tarjeta. Si no la reconoce, un asesor lo llamará.
! (Minutos después, una llamada): "Le habla el área de seguridad del banco. Para bloquear la compra le enviamos un código. Por favor dígamelo para confirmar que es usted."

# Análisis

- Miedo: una compra grande que no hiciste.
- Canal combinado: el SMS prepara la llamada y la hace creíble.
- La petición clave: dictar un código de verificación. Ese código es la llave que el atacante necesita para entrar a tu cuenta o autorizar la transacción.

# Qué hacer

Cuelga. Llama tú al número oficial que aparece al respaldo de tu tarjeta o en la aplicación del banco. Nunca compartas códigos de verificación con nadie, aunque diga ser del banco, de TI o de la empresa.

> Un código de verificación es como una llave de un solo uso: quien lo pide por teléfono está intentando abrir tu puerta.', 5, 3);

-- ---------- Modulo 4: Actuar y protegerse ----------

INSERT IGNORE INTO lecciones (modulo_id, titulo, contenido, minutos, orden) VALUES
(@m4, 'Cómo reportar un intento',
'Reportar un mensaje sospechoso protege a toda la organización: si a ti te llegó, probablemente también les llegó a otros. Un reporte rápido permite bloquear el remitente y avisar al resto antes de que alguien caiga.

# Pasos para reportar

- No hagas clic, no respondas y no reenvíes el mensaje a compañeros "para que lo vean".
- Usa el botón "Reportar phishing" de tu correo, si existe, o reenvía el mensaje como adjunto al área de TI o de seguridad.
- Si fue por SMS, WhatsApp o llamada, toma una captura de pantalla o anota el número, la hora y lo que te pidieron.
- Elimina el mensaje después de reportarlo.

# Reportar aunque no estés seguro

Es mejor un reporte de más que uno de menos. El equipo de seguridad prefiere revisar diez mensajes legítimos que dejar pasar un ataque real. Nadie te juzgará por preguntar.

> Reportar no es exagerar: es la forma más rápida de que un ataque se detenga en ti y no llegue a los demás.', 5, 1),

(@m4, 'Si ya hiciste clic: los primeros 15 minutos',
'Le puede pasar a cualquiera. Lo importante es actuar rápido y avisar: los primeros minutos marcan la diferencia.

# Si escribiste tu contraseña en una página falsa

- Cambia de inmediato la contraseña de esa cuenta desde la página oficial (no desde el enlace del mensaje).
- Si usas la misma contraseña en otros servicios, cámbiala también en todos ellos.
- Revisa que la verificación en dos pasos siga activa y cierra las sesiones abiertas.
- Avisa al área de TI o de seguridad, aunque ya hayas cambiado la contraseña.

# Si abriste un adjunto o instalaste algo

- Desconecta el equipo de la red (Wi-Fi o cable), pero no lo apagues: la información en memoria ayuda a investigar.
- Avisa a TI de inmediato y sigue sus instrucciones.

# Si hiciste un pago o diste datos bancarios

- Llama de inmediato a tu banco por su línea oficial para intentar detener la transacción.
- Informa al área financiera y a tu jefe directo.

> Avisar rápido no es admitir un error: es la acción que más reduce el daño. Ocultarlo es lo que convierte un incidente pequeño en uno grande.', 6, 2),

(@m4, 'Hábitos que te protegen',
'La seguridad no depende de detectar cada ataque a la perfección, sino de tener hábitos que te protejan incluso cuando algo se escapa.

- Activa la verificación en dos pasos (MFA) en el correo, el banco y todas las cuentas importantes. Aunque roben tu contraseña, no podrán entrar sin el segundo factor.
- Usa una contraseña distinta para cada servicio y un gestor de contraseñas para recordarlas.
- Entra a los sitios importantes escribiendo tú la dirección o desde un marcador, no desde enlaces de mensajes.
- Mantén el sistema operativo, el navegador y las aplicaciones actualizados.
- Verifica por un segundo canal cualquier petición de dinero, de datos o de cambios en cuentas bancarias.
- Comparte en redes sociales solo lo necesario sobre tu cargo y tu trabajo: es la materia prima del spear phishing.

# Tu lista de verificación de 10 segundos

- ¿Esperaba este mensaje?
- ¿El remitente y el enlace son de quien dicen ser?
- ¿Me pide prisa, secreto, dinero, contraseñas o códigos?
- ¿Puedo confirmarlo por otro canal?

> Detente, verifica y reporta. Con esos tres pasos detienes la gran mayoría de los ataques de phishing.', 5, 3);

-- ---------- Evaluacion final ----------

INSERT INTO evaluaciones (curso_id, titulo, descripcion, porcentaje_aprobacion, estado)
SELECT @curso, 'Evaluación final: Phishing',
       'Diez preguntas sobre todo el curso. Se aprueba con el 80 % de respuestas correctas; puedes volver a intentarlo si no lo logras.',
       80, 'activo'
WHERE @curso IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM evaluaciones
                  WHERE curso_id = @curso AND titulo = 'Evaluación final: Phishing');

SET @eval := (SELECT id FROM evaluaciones
              WHERE curso_id = @curso AND titulo = 'Evaluación final: Phishing');

INSERT IGNORE INTO preguntas (evaluacion_id, enunciado, orden) VALUES
(@eval, '¿Cuál es el objetivo principal de un ataque de phishing?', 1),
(@eval, 'Recibes un correo de "Soporte Microsoft" desde alertas@m1crosoft-support.com. ¿Qué indica la dirección?', 2),
(@eval, 'Un enlace muestra el texto "www.mibanco.com", pero al pasar el cursor aparece mibanco.com.validar-datos.net. ¿A qué sitio te lleva realmente?', 3),
(@eval, 'Una página de inicio de sesión tiene el candado (HTTPS) en la barra del navegador. ¿Qué significa?', 4),
(@eval, 'Abres una "factura" de Word que te pide "Habilitar contenido" para verla bien. ¿Qué haces?', 5),
(@eval, 'El gerente te escribe desde un Gmail personal pidiendo un pago urgente y confidencial a un proveedor nuevo. ¿Cuál es la mejor reacción?', 6),
(@eval, 'Te llaman "del banco" y te piden el código que acaba de llegarte por SMS para bloquear una compra. ¿Qué haces?', 7),
(@eval, 'Recibes un correo sospechoso pero no estás completamente seguro de que sea phishing. ¿Qué debes hacer?', 8),
(@eval, 'Escribiste tu contraseña en una página que resultó ser falsa. ¿Cuál es el primer paso?', 9),
(@eval, '¿Qué hábito reduce más el daño si un atacante consigue tu contraseña?', 10);

SET @p1  := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 1);
SET @p2  := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 2);
SET @p3  := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 3);
SET @p4  := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 4);
SET @p5  := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 5);
SET @p6  := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 6);
SET @p7  := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 7);
SET @p8  := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 8);
SET @p9  := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 9);
SET @p10 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 10);

INSERT IGNORE INTO opciones (pregunta_id, texto, es_correcta, orden) VALUES
(@p1, 'Engañarte para que entregues credenciales, ejecutes algo o muevas dinero', 1, 1),
(@p1, 'Hacer más lento tu computador', 0, 2),
(@p1, 'Enviarte publicidad de productos', 0, 3),
(@p1, 'Probar si tu correo funciona', 0, 4),

(@p2, 'Es legítimo porque el nombre visible dice "Soporte Microsoft"', 0, 1),
(@p2, 'Es un dominio falso que imita a Microsoft (un 1 en lugar de la i)', 1, 2),
(@p2, 'Es un servidor alterno oficial de Microsoft', 0, 3),
(@p2, 'No se puede saber nada mirando la dirección', 0, 4),

(@p3, 'A mibanco.com', 0, 1),
(@p3, 'A validar-datos.net', 1, 2),
(@p3, 'A www.mibanco.com, porque es el texto del enlace', 0, 3),
(@p3, 'A un sitio del gobierno que valida bancos', 0, 4),

(@p4, 'Que el sitio es oficial y seguro', 0, 1),
(@p4, 'Que la conexión está cifrada, pero el sitio puede ser falso', 1, 2),
(@p4, 'Que el banco verificó la página', 0, 3),
(@p4, 'Que puedes escribir tu contraseña sin revisar nada más', 0, 4),

(@p5, 'Lo habilito: si no, no puedo ver la factura', 0, 1),
(@p5, 'No lo habilito y reporto el correo', 1, 2),
(@p5, 'Lo reenvío a un compañero para que lo abra él', 0, 3),
(@p5, 'Lo habilito solo si el antivirus está activo', 0, 4),

(@p6, 'Hacer el pago rápido para no retrasar la negociación', 0, 1),
(@p6, 'Responder al correo pidiendo confirmación', 0, 2),
(@p6, 'Verificar con el gerente por un canal conocido y seguir el proceso formal de pagos', 1, 3),
(@p6, 'Pedir los datos de la cuenta por WhatsApp para mayor seguridad', 0, 4),

(@p7, 'Le dicto el código para que bloqueen la compra', 0, 1),
(@p7, 'Cuelgo y llamo al número oficial del banco', 1, 2),
(@p7, 'Le dicto solo la mitad del código', 0, 3),
(@p7, 'Le pido su nombre y luego le doy el código', 0, 4),

(@p8, 'Borrarlo y olvidarlo', 0, 1),
(@p8, 'Reenviarlo a los compañeros para preguntarles', 0, 2),
(@p8, 'Reportarlo al área de TI o de seguridad sin hacer clic', 1, 3),
(@p8, 'Responder al remitente preguntando si es real', 0, 4),

(@p9, 'Esperar a ver si pasa algo extraño', 0, 1),
(@p9, 'Cambiar la contraseña desde la página oficial y avisar a TI', 1, 2),
(@p9, 'Apagar el computador y no decir nada', 0, 3),
(@p9, 'Volver a la página falsa y cerrar sesión', 0, 4),

(@p10, 'Usar la misma contraseña en todas partes para no olvidarla', 0, 1),
(@p10, 'Activar la verificación en dos pasos (MFA)', 1, 2),
(@p10, 'Cambiar el fondo de pantalla con frecuencia', 0, 3),
(@p10, 'Guardar las contraseñas en un archivo del escritorio', 0, 4);



-- ============================================================
-- 6.6.2 RUTA "FUNDAMENTOS DE CIBERSEGURIDAD"
-- ============================================================

SET @curso := (SELECT id FROM cursos WHERE titulo = 'Fundamentos de Ciberseguridad' LIMIT 1);

INSERT IGNORE INTO modulos (curso_id, titulo, descripcion, orden)
SELECT @curso, t.titulo, t.descripcion, t.orden
FROM (
    SELECT 'Por qué importa la ciberseguridad' AS titulo,
           'Qué protegemos, quién ataca y por qué cada persona de la empresa es parte de la defensa.' AS descripcion, 1 AS orden
    UNION ALL SELECT 'Amenazas más comunes',
           'Malware, ransomware, ingeniería social y fugas de información: cómo funcionan y cómo se ven en el día a día.', 2
    UNION ALL SELECT 'Hábitos seguros en el trabajo',
           'Actualizaciones, redes, dispositivos, manejo de información y cómo reportar un incidente.', 3
) t
WHERE @curso IS NOT NULL;

SET @m1 := (SELECT id FROM modulos WHERE curso_id = @curso AND orden = 1);
SET @m2 := (SELECT id FROM modulos WHERE curso_id = @curso AND orden = 2);
SET @m3 := (SELECT id FROM modulos WHERE curso_id = @curso AND orden = 3);

-- ---------- Modulo 1: Por qué importa la ciberseguridad ----------

INSERT IGNORE INTO lecciones (modulo_id, titulo, contenido, minutos, orden)
SELECT * FROM (
SELECT @m1 AS modulo_id, 'Qué protegemos y por qué' AS titulo,
'La ciberseguridad es el conjunto de prácticas que protegen la información y los sistemas de una organización frente a accesos no autorizados, daños o robos.

No se trata solo de tecnología. Un firewall o un antivirus ayudan, pero la mayoría de los incidentes empiezan con una acción humana: un clic en un enlace falso, una contraseña repetida o un archivo compartido con la persona equivocada.

# Los tres pilares: la tríada CIA

- Confidencialidad: solo quien está autorizado puede ver la información.
- Integridad: la información es correcta y nadie la ha alterado sin permiso.
- Disponibilidad: la información y los sistemas funcionan cuando se necesitan.

Cada incidente rompe al menos uno de estos pilares. Una fuga de datos de clientes rompe la confidencialidad; un pago desviado a una cuenta falsa rompe la integridad; un ransomware que bloquea los equipos rompe la disponibilidad.

# Qué está en juego

- Dinero: fraudes, pagos desviados y costos de recuperación.
- Datos personales de clientes y empleados, protegidos por la Ley 1581 de 2012.
- Reputación: la confianza de los clientes tarda años en construirse y minutos en perderse.
- Continuidad: un ataque puede detener la operación durante días.

> La seguridad de la empresa es tan fuerte como su eslabón más débil. Cada persona, desde practicantes hasta directivos, es parte de la defensa.' AS contenido, 6 AS minutos, 1 AS orden
UNION ALL SELECT @m1, 'Quién ataca y cómo elige a sus víctimas',
'Es común pensar "a mí no me van a atacar, no soy importante". Los atacantes no piensan así: la mayoría de los ataques son automáticos y masivos, y buscan a quien sea más fácil de engañar.

# Tipos de atacantes

- Ciberdelincuentes: buscan dinero mediante fraudes, robo de cuentas o ransomware. Son la amenaza más frecuente.
- Personas internas: empleados o exempleados que, por descuido o con intención, exponen información.
- Hacktivistas: atacan por motivos políticos o sociales, para dañar la imagen de una organización.
- Grupos avanzados: muy organizados, atacan objetivos estratégicos durante meses sin ser detectados.

# Cómo eligen a sus víctimas

Los atacantes buscan la puerta abierta más fácil: un equipo sin actualizar, una contraseña filtrada en otro sitio, una persona con prisa que no revisa un correo. Las pequeñas y medianas empresas son objetivos frecuentes precisamente porque suelen tener menos controles.

También aprovechan la información pública: el sitio web de la empresa, los perfiles de LinkedIn y las redes sociales les dicen quién trabaja en finanzas, quién es el gerente y con qué proveedores se trabaja.

> No necesitas ser importante para ser un objetivo: basta con tener acceso a algo valioso, como tu correo, tu equipo o los datos de un cliente.', 6, 2
) t
WHERE t.modulo_id IS NOT NULL;

-- ---------- Modulo 2: Amenazas mas comunes ----------

INSERT IGNORE INTO lecciones (modulo_id, titulo, contenido, minutos, orden)
SELECT * FROM (
SELECT @m2 AS modulo_id, 'Malware y ransomware' AS titulo,
'Malware es cualquier programa diseñado para dañar un equipo, robar información o tomar el control de un sistema sin permiso.

# Formas frecuentes de malware

- Virus y gusanos: se copian a sí mismos y se propagan a otros archivos o equipos.
- Troyanos: se presentan como un programa útil (un instalador, una factura, un "crack") pero esconden código malicioso.
- Spyware y keyloggers: registran lo que escribes, incluidas tus contraseñas.
- Ransomware: cifra los archivos y exige un pago para devolverlos.

# Cómo entra el malware

- Adjuntos de correo que piden "habilitar contenido" o "habilitar macros".
- Programas descargados de sitios no oficiales o versiones piratas.
- Memorias USB de origen desconocido.
- Equipos sin actualizar, que tienen fallas de seguridad conocidas.

# El ransomware

Es uno de los ataques más dañinos para una empresa. En minutos cifra los archivos del equipo y de las carpetas compartidas de la red, y muestra un mensaje como este:

! Tus archivos han sido cifrados.
! Para recuperarlos paga 2 BTC antes de 72 horas.
! Si apagas el equipo, los archivos se perderán para siempre.

Pagar no garantiza recuperar la información y financia nuevos ataques. La verdadera protección son las copias de seguridad y la prevención.

> Si ves un mensaje de rescate o tus archivos cambian de nombre de repente, desconecta el equipo de la red (cable y wifi) y avisa de inmediato al área de TI. No lo apagues ni intentes arreglarlo tú.' AS contenido, 7 AS minutos, 1 AS orden
UNION ALL SELECT @m2, 'Ingeniería social y fuga de información',
'La ingeniería social es el arte de manipular a las personas para que entreguen información o hagan algo que no deberían. El phishing es su forma más conocida, pero no la única.

# Técnicas de ingeniería social

- Pretexto: el atacante inventa una historia creíble ("soy el técnico del proveedor y necesito tu usuario para revisar el sistema").
- Cebo: deja una memoria USB con una etiqueta llamativa ("Nómina 2026") esperando que alguien la conecte.
- Acceso por cortesía: sigue a un empleado para entrar a una oficina sin tarjeta, aprovechando que nadie quiere ser descortés.
- Suplantación por teléfono: llama haciéndose pasar por soporte técnico, un directivo o un banco.

# Fuga de información

No todos los incidentes son ataques. Muchas fugas ocurren por descuido:

- Enviar un archivo con datos de clientes al destinatario equivocado.
- Compartir un documento con "cualquier persona que tenga el enlace".
- Hablar de temas confidenciales en lugares públicos o en llamadas en altavoz.
- Dejar documentos impresos en la impresora o el equipo desbloqueado.

> Ante una solicitud inusual, verifica la identidad por un canal que tú conoces, no por el que te contactaron. Una persona legítima entenderá que lo hagas.', 6, 2
) t
WHERE t.modulo_id IS NOT NULL;

-- ---------- Modulo 3: Habitos seguros en el trabajo ----------

INSERT IGNORE INTO lecciones (modulo_id, titulo, contenido, minutos, orden)
SELECT * FROM (
SELECT @m3 AS modulo_id, 'Equipos, redes y dispositivos' AS titulo,
'Muchos ataques aprovechan descuidos sencillos con los equipos y las conexiones. Estos hábitos cierran la mayoría de esas puertas.

# Tu equipo

- Instala las actualizaciones del sistema y de los programas en cuanto estén disponibles: corrigen fallas que los atacantes ya conocen.
- Bloquea la pantalla cada vez que te levantes (Windows + L en Windows, Ctrl + Cmd + Q en Mac).
- Instala programas solo desde fuentes oficiales o con autorización de TI.
- No desactives el antivirus ni el firewall, aunque un programa te lo pida.

# Redes

- Evita las redes wifi públicas y abiertas (aeropuertos, cafés) para trabajar con información de la empresa.
- Si debes usarlas, conéctate mediante la VPN corporativa o usa los datos de tu celular.
- Desconfía de redes con nombres parecidos a los oficiales, como "Wifi-Empresa-Gratis".

# Dispositivos externos y móviles

- No conectes memorias USB que encuentres o que no conozcas.
- Protege tu celular con PIN o huella: también tiene acceso a tu correo y tus aplicaciones de trabajo.
- Si pierdes un equipo o un celular con información de la empresa, repórtalo el mismo día.

> Un equipo actualizado, bloqueado y conectado a una red confiable detiene una gran parte de los ataques automáticos.' AS contenido, 6 AS minutos, 1 AS orden
UNION ALL SELECT @m3, 'Manejo de información y reporte de incidentes',
'Cada persona maneja información de la empresa: de clientes, de empleados, financiera o estratégica. Protegerla es parte del trabajo diario.

# Clasifica antes de compartir

- Pública: puede publicarse sin riesgo (información del sitio web, catálogos).
- Interna: solo para empleados (procedimientos, comunicados internos).
- Confidencial: solo para quienes la necesitan (datos personales, contratos, nómina, información financiera).

Antes de enviar o compartir un archivo, pregúntate: ¿quién debe verlo realmente? ¿Estoy enviándolo a la persona correcta? ¿Usé el canal autorizado por la empresa?

# Escritorio y pantalla limpios

- No dejes documentos confidenciales sobre el escritorio ni en la impresora.
- Destruye los documentos impresos que ya no necesites en lugar de botarlos enteros.
- Cuida quién puede ver tu pantalla en lugares públicos.

# Qué es un incidente y cómo reportarlo

Un incidente es cualquier situación que pueda comprometer la información: un correo sospechoso, un archivo enviado por error, un equipo perdido, un mensaje de rescate o un comportamiento extraño de tu computador.

- Repórtalo de inmediato al área de TI o de seguridad.
- Cuenta qué pasó, cuándo y qué hiciste, sin ocultar detalles.
- No intentes resolverlo solo ni borres evidencias.

> Reportar a tiempo no es delatarte: es la forma más rápida de limitar el daño. Un incidente que se reporta en minutos cuesta mucho menos que uno que se descubre semanas después.', 7, 2
) t
WHERE t.modulo_id IS NOT NULL;

-- ---------- Evaluacion final ----------

INSERT INTO evaluaciones (curso_id, titulo, descripcion, porcentaje_aprobacion, estado)
SELECT @curso, 'Evaluación final: Fundamentos de Ciberseguridad',
       'Ocho preguntas sobre todo el curso. Se aprueba con el 70 % de respuestas correctas; puedes volver a intentarlo si no lo logras.',
       70, 'activo'
WHERE @curso IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM evaluaciones
                  WHERE curso_id = @curso AND titulo = 'Evaluación final: Fundamentos de Ciberseguridad');

SET @eval := (SELECT id FROM evaluaciones
              WHERE curso_id = @curso AND titulo = 'Evaluación final: Fundamentos de Ciberseguridad');

INSERT IGNORE INTO preguntas (evaluacion_id, enunciado, orden)
SELECT @eval, t.enunciado, t.orden
FROM (
    SELECT '¿Qué pilar de la seguridad se rompe cuando un ransomware bloquea los equipos y nadie puede trabajar?' AS enunciado, 1 AS orden
    UNION ALL SELECT 'Un correo de un cliente con su información personal se reenvía por error a un proveedor. ¿Qué pilar se vio afectado?', 2
    UNION ALL SELECT '¿Por qué los atacantes también atacan a empresas pequeñas y a empleados sin cargos importantes?', 3
    UNION ALL SELECT 'Encuentras en el parqueadero una memoria USB con la etiqueta "Nómina 2026". ¿Qué haces?', 4
    UNION ALL SELECT 'Tus archivos cambian de nombre y aparece un mensaje que exige un pago para recuperarlos. ¿Cuál es el primer paso?', 5
    UNION ALL SELECT 'Alguien llama diciendo ser técnico de un proveedor y te pide tu usuario y contraseña para "revisar el sistema". ¿Qué haces?', 6
    UNION ALL SELECT 'Necesitas trabajar con información de la empresa desde la wifi abierta de un café. ¿Qué es lo más seguro?', 7
    UNION ALL SELECT 'Enviaste por error un archivo confidencial a la persona equivocada. ¿Qué debes hacer?', 8
) t
WHERE @eval IS NOT NULL;

SET @p1 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 1);
SET @p2 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 2);
SET @p3 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 3);
SET @p4 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 4);
SET @p5 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 5);
SET @p6 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 6);
SET @p7 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 7);
SET @p8 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 8);

INSERT IGNORE INTO opciones (pregunta_id, texto, es_correcta, orden)
SELECT * FROM (
SELECT @p1 AS pregunta_id, 'Confidencialidad' AS texto, 0 AS es_correcta, 1 AS orden
UNION ALL SELECT @p1, 'Integridad', 0, 2
UNION ALL SELECT @p1, 'Disponibilidad', 1, 3
UNION ALL SELECT @p1, 'Ninguno, es solo un problema técnico', 0, 4

UNION ALL SELECT @p2, 'Confidencialidad', 1, 1
UNION ALL SELECT @p2, 'Disponibilidad', 0, 2
UNION ALL SELECT @p2, 'Integridad', 0, 3
UNION ALL SELECT @p2, 'Ninguno, porque el proveedor es de confianza', 0, 4

UNION ALL SELECT @p3, 'No lo hacen: solo atacan a grandes corporaciones', 0, 1
UNION ALL SELECT @p3, 'Porque muchos ataques son masivos y buscan la puerta más fácil, no la más importante', 1, 2
UNION ALL SELECT @p3, 'Porque las empresas pequeñas tienen más dinero', 0, 3
UNION ALL SELECT @p3, 'Por error: en realidad buscaban a otra persona', 0, 4

UNION ALL SELECT @p4, 'La conecto para saber de quién es y devolverla', 0, 1
UNION ALL SELECT @p4, 'La conecto en un equipo que no sea el mío', 0, 2
UNION ALL SELECT @p4, 'No la conecto y la entrego al área de TI', 1, 3
UNION ALL SELECT @p4, 'La conecto solo si el antivirus está activo', 0, 4

UNION ALL SELECT @p5, 'Pagar rápido para recuperar los archivos', 0, 1
UNION ALL SELECT @p5, 'Apagar el equipo y esperar', 0, 2
UNION ALL SELECT @p5, 'Desconectar el equipo de la red y avisar de inmediato a TI', 1, 3
UNION ALL SELECT @p5, 'Borrar los archivos afectados', 0, 4

UNION ALL SELECT @p6, 'Se los doy, porque es del proveedor', 0, 1
UNION ALL SELECT @p6, 'No los doy y verifico la solicitud con TI por un canal conocido', 1, 2
UNION ALL SELECT @p6, 'Le doy solo el usuario', 0, 3
UNION ALL SELECT @p6, 'Le pido que me envíe un correo y entonces se los doy', 0, 4

UNION ALL SELECT @p7, 'Conectarme normalmente, la red es del café', 0, 1
UNION ALL SELECT @p7, 'Usar la VPN corporativa o los datos de mi celular', 1, 2
UNION ALL SELECT @p7, 'Conectarme a la red llamada "Wifi-Empresa-Gratis"', 0, 3
UNION ALL SELECT @p7, 'Desactivar el firewall para que la conexión sea más rápida', 0, 4

UNION ALL SELECT @p8, 'No decir nada y esperar que no lo abran', 0, 1
UNION ALL SELECT @p8, 'Reportarlo de inmediato a TI o seguridad y contar qué pasó', 1, 2
UNION ALL SELECT @p8, 'Borrar el correo de enviados para que no quede rastro', 0, 3
UNION ALL SELECT @p8, 'Enviar el archivo correcto y olvidarlo', 0, 4
) t
WHERE t.pregunta_id IS NOT NULL;


-- ============================================================
-- 6.6.3 RUTA "SEGURIDAD DE CONTRASEÑAS"
-- ============================================================

SET @curso := (SELECT id FROM cursos WHERE titulo = 'Seguridad de Contraseñas' LIMIT 1);

INSERT IGNORE INTO modulos (curso_id, titulo, descripcion, orden)
SELECT @curso, t.titulo, t.descripcion, t.orden
FROM (
    SELECT 'Cómo se roban las contraseñas' AS titulo,
           'Los métodos que usan los atacantes para obtener o adivinar contraseñas y por qué reutilizarlas es tan peligroso.' AS descripcion, 1 AS orden
    UNION ALL SELECT 'Crear contraseñas fuertes',
           'Frases de contraseña, longitud y gestores de contraseñas para tener una clave distinta en cada servicio.', 2
    UNION ALL SELECT 'Verificación en dos pasos y buenas prácticas',
           'Cómo funciona la verificación en dos pasos (MFA), cómo usarla bien y qué hacer si tu contraseña se filtra.', 3
) t
WHERE @curso IS NOT NULL;

SET @m1 := (SELECT id FROM modulos WHERE curso_id = @curso AND orden = 1);
SET @m2 := (SELECT id FROM modulos WHERE curso_id = @curso AND orden = 2);
SET @m3 := (SELECT id FROM modulos WHERE curso_id = @curso AND orden = 3);

-- ---------- Modulo 1: Como se roban las contrasenas ----------

INSERT IGNORE INTO lecciones (modulo_id, titulo, contenido, minutos, orden)
SELECT * FROM (
SELECT @m1 AS modulo_id, 'Los métodos de los atacantes' AS titulo,
'Tu contraseña es la llave de tu correo, de los sistemas de la empresa y muchas veces de tu dinero. Los atacantes tienen varias formas de conseguirla, y casi ninguna requiere "hackear" nada sofisticado.

# Formas de obtener una contraseña

- Phishing: una página falsa idéntica a la real te pide iniciar sesión y guarda lo que escribes.
- Filtraciones: un sitio donde te registraste es atacado y su base de datos de usuarios y contraseñas se publica o se vende.
- Adivinación: el atacante prueba contraseñas comunes como 123456, Password1 o el nombre de la empresa seguido del año.
- Fuerza bruta: un programa prueba millones de combinaciones por segundo; las contraseñas cortas caen en minutos.
- Malware: un keylogger registra todo lo que escribes en el teclado.
- Mirar por encima del hombro, o encontrar la contraseña escrita en un papel pegado al monitor.

# Las contraseñas más usadas

Cada año, los estudios de contraseñas filtradas muestran la misma lista:

! 123456
! password
! qwerty
! Empresa2026
! NombreDeMiMascota1

Los atacantes prueban primero estas listas. Si tu contraseña se parece a alguna, se adivina en segundos.

> Una contraseña puede ser robada aunque sea muy fuerte (por ejemplo, con phishing). Por eso no basta con que sea fuerte: también debe ser única y estar protegida con un segundo factor.' AS contenido, 6 AS minutos, 1 AS orden
UNION ALL SELECT @m1, 'El peligro de reutilizar contraseñas',
'Reutilizar la misma contraseña en varios sitios es uno de los hábitos más riesgosos y uno de los más comunes.

# Cómo funciona el ataque

Se llama relleno de credenciales (credential stuffing):

- Un sitio pequeño donde te registraste hace años sufre una filtración.
- Tu correo y tu contraseña quedan en una lista que circula entre atacantes.
- Un programa prueba automáticamente esa misma combinación en cientos de servicios: correo, redes sociales, bancos, plataformas de la empresa.
- Si usaste la misma contraseña, el atacante entra sin que nadie haya atacado directamente esos servicios.

# Variaciones que no protegen

Cambiar solo un número o un símbolo (Maria2025, Maria2026, Maria2026!) no ayuda: los programas de los atacantes prueban esas variaciones de forma automática.

# Cómo saber si te afectó una filtración

Servicios como haveibeenpwned.com permiten consultar si tu correo aparece en filtraciones conocidas. Si aparece, cambia la contraseña de ese servicio y de cualquier otro donde la hayas repetido.

> Una filtración en un sitio sin importancia puede abrir la puerta a tu correo de trabajo. Cada servicio debe tener su propia contraseña.', 5, 2
) t
WHERE t.modulo_id IS NOT NULL;

-- ---------- Modulo 2: Crear contrasenas fuertes ----------

INSERT IGNORE INTO lecciones (modulo_id, titulo, contenido, minutos, orden)
SELECT * FROM (
SELECT @m2 AS modulo_id, 'Frases de contraseña' AS titulo,
'Durante años se recomendó crear contraseñas cortas y complicadas, como P@s5w0rd!. Son difíciles de recordar y, aun así, fáciles de descifrar para un programa. Hoy la recomendación es otra: la longitud importa más que la complejidad.

# Qué hace fuerte a una contraseña

- Longitud: al menos 12 caracteres; mejor 16 o más.
- Imprevisible: sin datos personales (nombres, fechas, mascotas, equipo de fútbol) ni el nombre de la empresa.
- Única: no se usa en ningún otro servicio.

# La frase de contraseña

Une cuatro o más palabras al azar que no formen una frase conocida, y agrega algún separador:

! Cactus-Lluvia-Tambor-Brújula
! nube azul come 7 libros raros

Son largas, fáciles de recordar y muy difíciles de adivinar. Evita frases célebres, letras de canciones o refranes, porque también están en las listas de los atacantes.

# Lo que debes evitar

- Datos personales o de la empresa.
- Secuencias de teclado como qwerty o 1q2w3e.
- Sustituir letras por números de forma predecible (a por @, o por 0): los programas ya lo prueban.

> Más larga es mejor que más rara. Una frase de cuatro palabras al azar es más segura y más fácil de recordar que una contraseña corta llena de símbolos.' AS contenido, 6 AS minutos, 1 AS orden
UNION ALL SELECT @m2, 'Gestores de contraseñas',
'Nadie puede recordar decenas de contraseñas largas y distintas. Para eso existen los gestores de contraseñas.

# Qué es un gestor de contraseñas

Es una aplicación que guarda todas tus contraseñas cifradas en una bóveda protegida por una única contraseña maestra. Además:

- Genera contraseñas largas y aleatorias para cada servicio.
- Las completa automáticamente solo en el sitio correcto, lo que ayuda a detectar páginas falsas.
- Avisa cuando una contraseña está repetida o apareció en una filtración.

Ejemplos conocidos son Bitwarden, 1Password, KeePass o el gestor integrado del navegador. En el trabajo, usa el que autorice el área de TI.

# La contraseña maestra

Es la única que debes recordar, así que debe ser una frase de contraseña larga y única, y debe estar protegida con verificación en dos pasos.

# Lo que no es un gestor de contraseñas

- Un archivo de Excel o de texto en el escritorio.
- Una nota en el celular.
- Un papel pegado al monitor o debajo del teclado.

Cualquiera que acceda a tu equipo o a tu escritorio puede leerlos.

> Con un gestor solo necesitas recordar una contraseña fuerte. Todas las demás pueden ser largas, aleatorias y distintas.', 6, 2
) t
WHERE t.modulo_id IS NOT NULL;

-- ---------- Modulo 3: Verificacion en dos pasos y buenas practicas ----------

INSERT IGNORE INTO lecciones (modulo_id, titulo, contenido, minutos, orden)
SELECT * FROM (
SELECT @m3 AS modulo_id, 'Verificación en dos pasos (MFA)' AS titulo,
'La verificación en dos pasos, también llamada autenticación multifactor o MFA, pide algo más que la contraseña para iniciar sesión. Así, aunque un atacante consiga tu contraseña, no puede entrar.

# Los factores de autenticación

- Algo que sabes: tu contraseña o PIN.
- Algo que tienes: tu celular, una aplicación autenticadora o una llave de seguridad física.
- Algo que eres: tu huella o tu rostro.

# Opciones de segundo factor, de más a menos seguras

- Llaves de seguridad físicas (USB o NFC).
- Aplicaciones autenticadoras como Microsoft Authenticator o Google Authenticator.
- Notificaciones en el celular para aprobar el inicio de sesión.
- Códigos por SMS: mejor que nada, aunque pueden ser interceptados.

# Fatiga de MFA

Algunos atacantes que ya tienen tu contraseña envían muchas solicitudes de aprobación seguidas, esperando que aceptes una por cansancio o por error.

! Solicitud de inicio de sesión: ¿Eres tú?  [Aprobar] [Rechazar]
! (recibida a las 2:14 a. m., sin que estuvieras iniciando sesión)

Si recibes una solicitud que no iniciaste tú, recházala: significa que alguien tiene tu contraseña. Cámbiala y avisa a TI.

> Nunca compartas un código de verificación con nadie, ni siquiera con alguien que dice ser de soporte técnico o del banco. Quien lo pide está intentando entrar a tu cuenta.' AS contenido, 6 AS minutos, 1 AS orden
UNION ALL SELECT @m3, 'Si tu contraseña se filtra',
'Aunque sigas todas las buenas prácticas, una contraseña puede quedar expuesta por una filtración de un servicio o por un descuido. Lo importante es actuar rápido.

# Señales de que tu cuenta está comprometida

- Recibes avisos de inicio de sesión o de cambio de contraseña que no hiciste.
- Aparecen correos enviados o reglas de reenvío que no creaste.
- Tus contactos reciben mensajes extraños desde tu cuenta.
- Recibes solicitudes de MFA que no iniciaste.

# Qué hacer en los primeros minutos

- Cambia la contraseña desde el sitio oficial (escribe tú la dirección; no uses enlaces de correos).
- Cambia también la contraseña en cualquier otro servicio donde la hayas repetido.
- Cierra las sesiones abiertas en otros dispositivos.
- Activa la verificación en dos pasos si no la tenías.
- Si es una cuenta de la empresa, avisa de inmediato al área de TI.

# Buenas prácticas para el día a día

- Nunca compartas tu contraseña, ni con compañeros ni con tu jefe; cada persona debe tener su propio acceso.
- No la escribas en papeles ni en archivos sin protección.
- Cierra sesión en equipos compartidos o públicos.
- Cambia la contraseña cuando sospeches que fue expuesta, no por calendario.

> Una contraseña única, larga, guardada en un gestor y protegida con MFA hace que robar tu cuenta sea muy difícil. Y si algo pasa, reportarlo rápido limita el daño.', 5, 2
) t
WHERE t.modulo_id IS NOT NULL;

-- ---------- Evaluacion final ----------

INSERT INTO evaluaciones (curso_id, titulo, descripcion, porcentaje_aprobacion, estado)
SELECT @curso, 'Evaluación final: Seguridad de Contraseñas',
       'Ocho preguntas sobre todo el curso. Se aprueba con el 70 % de respuestas correctas; puedes volver a intentarlo si no lo logras.',
       70, 'activo'
WHERE @curso IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM evaluaciones
                  WHERE curso_id = @curso AND titulo = 'Evaluación final: Seguridad de Contraseñas');

SET @eval := (SELECT id FROM evaluaciones
              WHERE curso_id = @curso AND titulo = 'Evaluación final: Seguridad de Contraseñas');

INSERT IGNORE INTO preguntas (evaluacion_id, enunciado, orden)
SELECT @eval, t.enunciado, t.orden
FROM (
    SELECT '¿Qué es el relleno de credenciales (credential stuffing)?' AS enunciado, 1 AS orden
    UNION ALL SELECT '¿Cuál de estas contraseñas es la más segura?', 2
    UNION ALL SELECT 'Tu contraseña es Maria2025 y debes cambiarla. ¿Cuál es la mejor opción?', 3
    UNION ALL SELECT '¿Dónde es más seguro guardar tus contraseñas?', 4
    UNION ALL SELECT '¿Para qué sirve la verificación en dos pasos (MFA)?', 5
    UNION ALL SELECT 'A las 2 a. m. recibes en tu celular una solicitud para aprobar un inicio de sesión que no hiciste. ¿Qué haces?', 6
    UNION ALL SELECT 'Un compañero te pide tu contraseña para revisar algo urgente en tu cuenta mientras estás de vacaciones. ¿Qué haces?', 7
    UNION ALL SELECT 'Te enteras de que un sitio donde te registraste sufrió una filtración. ¿Qué debes hacer?', 8
) t
WHERE @eval IS NOT NULL;

SET @p1 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 1);
SET @p2 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 2);
SET @p3 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 3);
SET @p4 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 4);
SET @p5 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 5);
SET @p6 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 6);
SET @p7 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 7);
SET @p8 := (SELECT id FROM preguntas WHERE evaluacion_id = @eval AND orden = 8);

INSERT IGNORE INTO opciones (pregunta_id, texto, es_correcta, orden)
SELECT * FROM (
SELECT @p1 AS pregunta_id, 'Probar contraseñas filtradas de un sitio en muchos otros servicios' AS texto, 1 AS es_correcta, 1 AS orden
UNION ALL SELECT @p1, 'Llenar un formulario con datos falsos', 0, 2
UNION ALL SELECT @p1, 'Guardar contraseñas en el navegador', 0, 3
UNION ALL SELECT @p1, 'Cambiar la contraseña cada mes', 0, 4

UNION ALL SELECT @p2, 'P@s5w0rd!', 0, 1
UNION ALL SELECT @p2, 'Empresa2026', 0, 2
UNION ALL SELECT @p2, 'Cactus-Lluvia-Tambor-Brújula', 1, 3
UNION ALL SELECT @p2, 'qwerty123456', 0, 4

UNION ALL SELECT @p3, 'Maria2026', 0, 1
UNION ALL SELECT @p3, 'Maria2025!', 0, 2
UNION ALL SELECT @p3, 'Una frase nueva de cuatro palabras al azar, sin datos personales', 1, 3
UNION ALL SELECT @p3, 'M@r1@2025', 0, 4

UNION ALL SELECT @p4, 'En un archivo de Excel en el escritorio', 0, 1
UNION ALL SELECT @p4, 'En un gestor de contraseñas protegido con una contraseña maestra y MFA', 1, 2
UNION ALL SELECT @p4, 'En una nota del celular', 0, 3
UNION ALL SELECT @p4, 'En un papel debajo del teclado', 0, 4

UNION ALL SELECT @p5, 'Para no tener que usar contraseña', 0, 1
UNION ALL SELECT @p5, 'Para que un atacante no pueda entrar aunque tenga tu contraseña', 1, 2
UNION ALL SELECT @p5, 'Para que la contraseña no caduque', 0, 3
UNION ALL SELECT @p5, 'Para iniciar sesión más rápido', 0, 4

UNION ALL SELECT @p6, 'La apruebo para que deje de llegar', 0, 1
UNION ALL SELECT @p6, 'La ignoro y sigo durmiendo', 0, 2
UNION ALL SELECT @p6, 'La rechazo, cambio la contraseña y aviso a TI', 1, 3
UNION ALL SELECT @p6, 'La apruebo y reviso la cuenta al día siguiente', 0, 4

UNION ALL SELECT @p7, 'Se la doy porque es un compañero de confianza', 0, 1
UNION ALL SELECT @p7, 'Se la doy y la cambio cuando vuelva', 0, 2
UNION ALL SELECT @p7, 'No la comparto y le sugiero pedir a TI el acceso que necesita', 1, 3
UNION ALL SELECT @p7, 'Se la envío por WhatsApp para que quede registro', 0, 4

UNION ALL SELECT @p8, 'Nada, si no he notado nada raro', 0, 1
UNION ALL SELECT @p8, 'Cambiar la contraseña en ese sitio y en cualquier otro donde la haya repetido', 1, 2
UNION ALL SELECT @p8, 'Cambiar solo el último número de la contraseña', 0, 3
UNION ALL SELECT @p8, 'Borrar mi cuenta de correo', 0, 4
) t
WHERE t.pregunta_id IS NOT NULL;


-- 6.7 Planes de capacitación (precios de ejemplo en pesos colombianos;
--     se cambian aquí o directamente en la tabla)
INSERT INTO planes (id, nombre, descripcion, max_estudiantes, duracion_meses, precio, estado) VALUES
    (1, 'Básico',
        'Hasta 25 estudiantes. Todas las rutas de aprendizaje, evaluaciones y reportes de avance.',
        25, 12, 1200000.00, 'activo'),
    (2, 'Profesional',
        'Hasta 100 estudiantes. Todo lo del Básico más carga masiva por CSV y consola de seguimiento.',
        100, 12, 3900000.00, 'activo'),
    (3, 'Empresarial',
        'Estudiantes ilimitados. Todo lo del Profesional más acompañamiento en la implementación.',
        NULL, 12, 8500000.00, 'activo');


-- 6.8 Avance de ejemplo (coincide con los estados de 6.5), para que el
--     Seguimiento y la Consola de la empresa no aparezcan vacíos.
--     Los ids de lecciones y de la evaluación final se buscan por curso,
--     porque se generan solos en 6.6.

-- Laura (4): todas las lecciones de "Fundamentos de Ciberseguridad" (curso 1)
INSERT INTO lecciones_completadas (usuario_id, leccion_id, fecha)
SELECT 4, l.id, NOW() - INTERVAL 6 DAY
FROM lecciones l
JOIN modulos m ON m.id = l.modulo_id
WHERE m.curso_id = 1;

-- Carlos (5): las 3 primeras lecciones del mismo curso
INSERT INTO lecciones_completadas (usuario_id, leccion_id, fecha)
SELECT 5, t.id, NOW() - INTERVAL 2 DAY
FROM (
    SELECT l.id
    FROM lecciones l
    JOIN modulos m ON m.id = l.modulo_id
    WHERE m.curso_id = 1
    ORDER BY m.orden, l.orden
    LIMIT 3
) t;

-- Intentos de evaluación (puntaje = correctas * 100 / total; aprueba con 70)
INSERT INTO intentos_evaluacion (usuario_id, evaluacion_id, correctas, total, puntaje, aprobado, fecha)
SELECT 4, e.id, 7, 8, 88, 1, NOW() - INTERVAL 5 DAY     -- Laura: evaluación final del curso 1
FROM evaluaciones e
WHERE e.curso_id = 1
  AND EXISTS (SELECT 1 FROM preguntas p WHERE p.evaluacion_id = e.id)
ORDER BY e.id
LIMIT 1;

INSERT INTO intentos_evaluacion (usuario_id, evaluacion_id, correctas, total, puntaje, aprobado, fecha) VALUES
    (4, 1, 5, 10, 50, 0, NOW() - INTERVAL 4 DAY),   -- asignación 2: Laura, reprobada
    (5, 1, 17, 20, 85, 1, NOW() - INTERVAL 3 DAY),  -- asignación 6: Carlos, aprobada
    (7, 2, 6, 10, 60, 0, NOW() - INTERVAL 3 DAY),   -- asignación 7: María, reprobada
    (4, 2, 8, 10, 80, 1, NOW() - INTERVAL 1 DAY);   -- asignación 8: Laura, aprobada


-- ============================================================
-- 7. VERIFICACIÓN (cantidad de filas por tabla)
-- ============================================================

SELECT 'empresas' AS tabla, COUNT(*) AS filas FROM empresas
UNION ALL SELECT 'usuarios',     COUNT(*) FROM usuarios
UNION ALL SELECT 'cursos',       COUNT(*) FROM cursos
UNION ALL SELECT 'evaluaciones', COUNT(*) FROM evaluaciones
UNION ALL SELECT 'asignaciones', COUNT(*) FROM asignaciones
UNION ALL SELECT 'preguntas',    COUNT(*) FROM preguntas
UNION ALL SELECT 'opciones',     COUNT(*) FROM opciones
UNION ALL SELECT 'modulos',      COUNT(*) FROM modulos
UNION ALL SELECT 'lecciones',    COUNT(*) FROM lecciones
UNION ALL SELECT 'planes',       COUNT(*) FROM planes
UNION ALL SELECT 'lecciones_completadas', COUNT(*) FROM lecciones_completadas
UNION ALL SELECT 'intentos_evaluacion',   COUNT(*) FROM intentos_evaluacion;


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
