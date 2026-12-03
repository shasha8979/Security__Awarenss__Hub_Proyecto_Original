#!/usr/bin/env bash
# ============================================================
# Pruebas de la carga masiva por CSV - SAH (Sesion 8 + regla D23)
#
# Uso (Git Bash):  bash docs/evidencias/api/probar-api-csv.sh 'CONTRASENA_ADMIN'
# Requiere la aplicacion corriendo en http://localhost:8080 y los datos
# que crea probar-api-sah.sh (ejecutalo antes):
#   - empresa "SecureCorp Pruebas API" (NIT 900765432-1)
#   - administrador de empresa jefe.api@sah-pruebas.com
#
# Dos cargas, cada una con su archivo de ejemplo:
#   1. Admin del sistema   -> POST /api/usuarios/carga-csv
#      administradores-ejemplo.csv (7 filas): 2 admin_empresa validos y
#      5 con error. Si el archivo trae estudiantes -> 403 (D23).
#   2. Admin de empresa    -> POST /api/estudiantes/carga-csv
#      estudiantes-ejemplo.csv (5 filas): 2 estudiantes validos y 3 con
#      error. Todos quedan en la empresa del administrador.
# La primera ejecucion registra los validos; las siguientes registran 0,
# porque los correos ya existen (la API no borra usuarios).
# Con MAIL_ENABLED=true cada usuario recibe su contraseña temporal.
# ============================================================

API="http://localhost:8080/api"
ADMIN="admin@sah.com:${1:?Indica la contrasena del admin como primer argumento}"
JEFE="jefe.api@sah-pruebas.com:Jefe-Api-2026"
DIR="$(cd "$(dirname "$0")" && pwd)"
command -v cygpath >/dev/null 2>&1 && DIR="$(cygpath -m "$DIR")"
CSV_ADMIN="$DIR/administradores-ejemplo.csv"
CSV_EST="$DIR/estudiantes-ejemplo.csv"
RUTA="$API/usuarios/carga-csv"
RUTA_EST="$API/estudiantes/carga-csv"

TMP="$(mktemp -d)"
command -v cygpath >/dev/null 2>&1 && TMP="$(cygpath -m "$TMP")"
TOTAL=0; FALLAS=0

prueba() {  # prueba "<descripcion>" <codigo_esperado> <curl args...>
  local desc="$1" esperado="$2"; shift 2
  local codigo
  codigo=$(curl -s -o "$TMP/cuerpo.json" -w "%{http_code}" "$@")
  TOTAL=$((TOTAL+1))
  local marca="OK  "; if [ "$codigo" != "$esperado" ]; then marca="FALLA"; FALLAS=$((FALLAS+1)); fi
  printf "%s | esperado %s | obtenido %s | %s\n" "$marca" "$esperado" "$codigo" "$desc"
  printf "       %s\n" "$(head -c 400 "$TMP/cuerpo.json" | tr -d '\n')"
}

# Verificacion previa: si una clave no sirve, todas las pruebas darian
# 401 y el resultado no diria nada util
for credencial in "$ADMIN" "$JEFE"; do
  VERIFICACION=$(curl -s -o /dev/null -w "%{http_code}" -u "$credencial" "$API/cursos")
  if [ "$VERIFICACION" != "200" ]; then
    echo "ERROR: la API respondio $VERIFICACION al autenticar a ${credencial%%:*}."
    echo "  - Revisa la contrasena del admin (entre comillas simples: 'mi clave')."
    echo "  - Si tiene tildes o ñ, Git Bash puede enviarla mal: usa una clave sin ellas"
    echo "    (cambiala en la pantalla Usuarios, con el boton Editar)."
    echo "  - jefe.api@sah-pruebas.com lo crea probar-api-sah.sh: ejecutalo antes."
    echo "  - Comprueba que la aplicacion este corriendo en http://localhost:8080."
    rm -rf "$TMP"
    exit 1
  fi
done

printf 'texto' > "$TMP/usuarios.txt"
printf '\n' > "$TMP/vacio.csv"
printf 'nombres;apellidos\nAna;Gomez\n' > "$TMP/sin-columnas.csv"
printf 'nombres;apellidos;correo;nit_empresa;rol\nA;B;colado.csv@sah-pruebas.com;900765432-1;empleado\n' > "$TMP/con-estudiante.csv"

echo "========== CARGA DEL ADMIN DEL SISTEMA (administradores de empresa) =========="
prueba "Carga de administradores-ejemplo.csv (resumen con errores por linea)" 200 \
  -u "$ADMIN" -F "archivo=@$CSV_ADMIN;type=text/csv" "$RUTA"
prueba "Archivo con un estudiante: el admin no puede crearlos" 403 \
  -u "$ADMIN" -F "archivo=@$TMP/con-estudiante.csv;type=text/csv" "$RUTA"
prueba "Sin credenciales" 401 -F "archivo=@$CSV_ADMIN;type=text/csv" "$RUTA"
prueba "Credenciales incorrectas" 401 -u "admin@sah.com:clave-incorrecta" \
  -F "archivo=@$CSV_ADMIN;type=text/csv" "$RUTA"
prueba "Archivo que no es .csv" 400 -u "$ADMIN" -F "archivo=@$TMP/usuarios.txt" "$RUTA"
prueba "Archivo vacio" 400 -u "$ADMIN" -F "archivo=@$TMP/vacio.csv" "$RUTA"
prueba "Cabecera sin columnas obligatorias" 400 -u "$ADMIN" \
  -F "archivo=@$TMP/sin-columnas.csv" "$RUTA"
prueba "Sin campo 'archivo'" 400 -u "$ADMIN" -F "otro=@$CSV_ADMIN" "$RUTA"
prueba "Cuerpo JSON en lugar de multipart" 415 -u "$ADMIN" \
  -H "Content-Type: application/json" -d '{}' "$RUTA"

echo
echo "========== CARGA DEL ADMIN DE EMPRESA (estudiantes de su empresa) =========="
prueba "Carga de estudiantes-ejemplo.csv (resumen con errores por linea)" 200 \
  -u "$JEFE" -F "archivo=@$CSV_EST;type=text/csv" "$RUTA_EST"
prueba "Admin del sistema en la carga de estudiantes" 403 \
  -u "$ADMIN" -F "archivo=@$CSV_EST;type=text/csv" "$RUTA_EST"
prueba "Admin de empresa en la carga de administradores" 403 \
  -u "$JEFE" -F "archivo=@$CSV_ADMIN;type=text/csv" "$RUTA"

echo
echo "Resultado: $((TOTAL-FALLAS))/$TOTAL pruebas correctas"
rm -rf "$TMP"
[ "$FALLAS" -eq 0 ]
