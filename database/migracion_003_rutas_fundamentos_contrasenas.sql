-- ============================================================
-- MIGRACION 003: contenido de las rutas de aprendizaje de
-- "Fundamentos de Ciberseguridad" y "Seguridad de Contraseñas"
-- ============================================================
-- Requiere haber ejecutado antes:
--   database/migracion_001_roles_empresas_asignaciones.sql (crea los cursos)
--   database/migracion_002_ruta_aprendizaje.sql            (crea las tablas)
--
-- No modifica las filas de los cursos: solo les agrega modulos,
-- lecciones y una evaluacion final. Si un curso no existe (por
-- ejemplo, se le cambio el titulo), su bloque no inserta nada.
--
-- Es idempotente: se puede ejecutar varias veces sin duplicar datos.
--
-- Ejecutar en phpMyAdmin (pestaña Importar) o en PowerShell:
--   Get-Content database\migracion_003_rutas_fundamentos_contrasenas.sql -Raw -Encoding UTF8 |
--     C:\xampp\mysql\bin\mysql.exe -u root -p --default-character-set=utf8mb4
--
-- Formato del contenido: el mismo de la migracion 002
-- (# subtitulo, - lista, > recuadro "Recuerda", ! ejemplo).
-- ============================================================

USE security_awareness_hub;

-- ============================================================
-- 1. RUTA "FUNDAMENTOS DE CIBERSEGURIDAD"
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
-- 2. RUTA "SEGURIDAD DE CONTRASEÑAS"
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
