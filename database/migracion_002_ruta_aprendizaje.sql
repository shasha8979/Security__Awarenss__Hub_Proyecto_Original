-- ============================================================
-- MIGRACION 002: ruta de aprendizaje (modulos, lecciones,
-- progreso del estudiante e intentos de evaluacion)
-- ============================================================
-- Requiere haber ejecutado antes:
--   database/security_awareness_hub.sql
--   database/migracion_001_roles_empresas_asignaciones.sql
--
-- Es idempotente: se puede ejecutar varias veces sin duplicar datos
-- (CREATE ... IF NOT EXISTS, INSERT IGNORE sobre claves unicas y
-- WHERE NOT EXISTS).
--
-- Ejecutar en phpMyAdmin (pestaña SQL) o en PowerShell:
--   Get-Content database\migracion_002_ruta_aprendizaje.sql -Raw -Encoding UTF8 |
--     C:\xampp\mysql\bin\mysql.exe -u root -p --default-character-set=utf8mb4
--
-- Formato del contenido de una leccion (columna lecciones.contenido):
--   * Los bloques se separan con una linea en blanco.
--   * "# Texto"      -> subtitulo
--   * "- Texto"      -> cada linea es un elemento de lista
--   * "> Texto"      -> recuadro destacado ("Recuerda")
--   * "! Texto"      -> recuadro de ejemplo (un mensaje sospechoso)
--   * Cualquier otro bloque es un parrafo.
-- La aplicacion lo muestra siempre como texto (th:text): no se
-- interpreta HTML, asi que el contenido no puede inyectar codigo.
-- ============================================================

USE security_awareness_hub;

-- ============================================================
-- 1. MODULOS DE UN CURSO
-- ============================================================

CREATE TABLE IF NOT EXISTS modulos (
    id INT AUTO_INCREMENT PRIMARY KEY,
    curso_id INT NOT NULL,
    titulo VARCHAR(150) NOT NULL,
    descripcion TEXT NOT NULL,
    orden INT NOT NULL,
    CONSTRAINT fk_modulos_curso
        FOREIGN KEY (curso_id) REFERENCES cursos(id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT uq_modulos_curso_orden UNIQUE (curso_id, orden)
) ENGINE=InnoDB
DEFAULT CHARSET=utf8mb4
COLLATE=utf8mb4_unicode_ci;

-- ============================================================
-- 2. LECCIONES DE UN MODULO
-- ============================================================

CREATE TABLE IF NOT EXISTS lecciones (
    id INT AUTO_INCREMENT PRIMARY KEY,
    modulo_id INT NOT NULL,
    titulo VARCHAR(150) NOT NULL,
    contenido TEXT NOT NULL,
    minutos INT NOT NULL DEFAULT 5,
    orden INT NOT NULL,
    CONSTRAINT fk_lecciones_modulo
        FOREIGN KEY (modulo_id) REFERENCES modulos(id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT uq_lecciones_modulo_orden UNIQUE (modulo_id, orden)
) ENGINE=InnoDB
DEFAULT CHARSET=utf8mb4
COLLATE=utf8mb4_unicode_ci;

-- ============================================================
-- 3. LECCIONES COMPLETADAS POR CADA ESTUDIANTE
-- ============================================================

CREATE TABLE IF NOT EXISTS lecciones_completadas (
    id INT AUTO_INCREMENT PRIMARY KEY,
    usuario_id INT NOT NULL,
    leccion_id INT NOT NULL,
    fecha DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_lecc_completadas_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios(id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_lecc_completadas_leccion
        FOREIGN KEY (leccion_id) REFERENCES lecciones(id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT uq_lecc_completadas UNIQUE (usuario_id, leccion_id)
) ENGINE=InnoDB
DEFAULT CHARSET=utf8mb4
COLLATE=utf8mb4_unicode_ci;

-- ============================================================
-- 4. INTENTOS DE EVALUACION (notas)
-- ============================================================
-- Cada envio del cuestionario queda registrado. "aprobado" se guarda
-- porque el porcentaje de aprobacion de la evaluacion puede cambiar
-- despues: el resultado de un intento no debe cambiar con el.

CREATE TABLE IF NOT EXISTS intentos_evaluacion (
    id INT AUTO_INCREMENT PRIMARY KEY,
    usuario_id INT NOT NULL,
    evaluacion_id INT NOT NULL,
    correctas INT NOT NULL,
    total INT NOT NULL,
    puntaje INT NOT NULL,
    aprobado TINYINT(1) NOT NULL,
    fecha DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_intentos_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios(id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_intentos_evaluacion
        FOREIGN KEY (evaluacion_id) REFERENCES evaluaciones(id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT chk_intentos_puntaje CHECK (puntaje BETWEEN 0 AND 100)
) ENGINE=InnoDB
DEFAULT CHARSET=utf8mb4
COLLATE=utf8mb4_unicode_ci;

CREATE INDEX IF NOT EXISTS idx_modulos_curso ON modulos(curso_id);
CREATE INDEX IF NOT EXISTS idx_lecciones_modulo ON lecciones(modulo_id);
CREATE INDEX IF NOT EXISTS idx_intentos_usuario_eval ON intentos_evaluacion(usuario_id, evaluacion_id);

-- Preguntas y opciones (tablas de la migracion 001): un orden unico
-- dentro de su evaluacion / pregunta, para poder cargarlas sin duplicar
CREATE UNIQUE INDEX IF NOT EXISTS uq_preguntas_evaluacion_orden ON preguntas(evaluacion_id, orden);
CREATE UNIQUE INDEX IF NOT EXISTS uq_opciones_pregunta_orden ON opciones(pregunta_id, orden);


-- ============================================================
-- 5. CONTENIDO: RUTA "PHISHING: DETECTA, EVITA Y REPORTA"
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
