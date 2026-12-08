# Análisis fotográfico compartido

La pantalla mantiene la foto y presenta el resultado en una tarjeta de observación y entre tres y cinco tarjetas numeradas. La primera indicación se ve completa; las indicaciones largas restantes se pueden ampliar. Se conservan cámara, galería, reintento, navegación y estado del Presenter. Las recomendaciones son orientación por IA, no una certificación de seguridad.

## Compilación de los colaboradores

Android ya no lee RIESGORA_GEMINI_API_KEY ni ejecuta leer_clave_compilacion.ps1. La clave de Gemini permanece únicamente en el servidor. Clonar y compilar el proyecto no requiere crear clave_protegida.txt en cada laptop.

La propiedad no secreta analisisApiUrl ya está configurada en gradle.properties con la dirección HTTPS del servicio compartido:

```properties
analisisApiUrl=https://riesgora-analisis.onrender.com/
```

Los colaboradores solo necesitan actualizar esta rama, compilar e iniciar sesión normalmente en la app. No deben crear cuentas de Gemini ni Render, copiar claves privadas, iniciar Node o preparar enlaces USB para el análisis. La dirección se comparte en el repositorio; las credenciales permanecen en el servidor. Se necesita conexión a Internet.

Para una prueba local independiente del despliegue:

```powershell
.\gradlew.bat :app:assembleDebug -PanalisisApiUrl=http://127.0.0.1:3031/
```

En un celular conectado a esa computadora se necesita adb reverse tcp:3031 tcp:3031. Un emulador puede utilizar http://10.0.2.2:3031/. Estos enlaces son solo para la prueba local; usuarios en redes distintas requieren el servicio HTTPS de Internet.

## Servidor nuevo en Render

El servicio riesgora-analisis está creado en Render con plan gratuito, Node 24.14.1 y despliegue automático desactivado. Su código se publica desde la rama codex/analisis-compartido, directorio backend_analisis. package.json no necesita dependencias externas y requiere Node 22 o posterior. La plantilla backend_analisis/render.yaml documenta la configuración para reproducir el despliegue.

El plan gratuito suspende la instancia por inactividad; el primer análisis puede demorarse 50 segundos o más mientras despiertan el análisis y el servicio de sesión. Android espera hasta 180 segundos y el verificador de sesión hasta 60 segundos. Un fallo de red con resultado incierto no repite automáticamente una consulta a Gemini.

Configuración de un Web Service desde este repositorio:

- Directorio raíz: backend_analisis.
- Comando de construcción: node --check server.js.
- Comando de inicio: node server.js.
- ANALISIS_MODO: publico.
- ANALISIS_HOST: 0.0.0.0.
- GEMINI_MODEL: gemini-3.1-flash-lite.
- GEMINI_API_KEY: introducir exclusivamente como secreto de Render.
- ANALISIS_AUTH_URL: https://riesgo-rapp-iuxu.onrender.com/ruta_protegida.php.

El servidor usa el PORT asignado por el proveedor. GET /health debe indicar versión 2 y servicio configurado. POST /api/analisis recibe imagenBase64 y mimeType, y devuelve resumen, acciones y estadísticas de tokens. El JSON generado por Gemini se valida antes de enviarlo a Android.

El servicio público verifica el Bearer de la sesión por HTTPS y exige HTTP 200 y autorizado=true. Si el verificador devuelve usuario.id se limita por usuario; el login actual solo confirma autorizado, por lo que el límite individual se aplica al hash de la sesión verificada, no a una persona. Volver a iniciar sesión puede crear otro contador, pero todas las sesiones comparten el tope diario total. Nunca se confía en un ID proporcionado por el cliente ni se decodifica un JWT para considerarlo autorizado.

Las cuotas y la concurrencia se pueden configurar mediante ANALISIS_LIMITE_MINUTO, ANALISIS_LIMITE_DIA, ANALISIS_LIMITE_TOTAL_DIA y ANALISIS_SIMULTANEOS. Los contadores son de la instancia y se reinician con el proceso o despliegue; no son un techo persistente de facturación ni coordinan varias réplicas. No se registran fotos, respuestas completas, claves ni sesiones. Las fotografías se procesan en memoria.

## Prueba del servidor en esta computadora

La configuración privada DPAPI ya existente puede reutilizarse únicamente en la computadora y usuario que la crearon. configurar_backend.ps1 la solicita mediante entrada oculta; ese archivo es para el servidor, no para los colaboradores Android. El lector antiguo se conserva como respaldo y no debe ejecutarse manualmente porque entrega su salida en texto al proceso llamador.

```powershell
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\backend_analisis\iniciar_backend.ps1
```

El modo local escucha solo en loopback. El modo LAN requiere selección explícita. El modo público exige un verificador HTTPS configurado. No se abre el cortafuegos ni se configura el router automáticamente.

```powershell
Set-Location .\backend_analisis
npm test
```

Las pruebas automatizadas utilizan un proveedor simulado. Una comprobación con Gemini real debe informarse por separado; aprobar las pruebas simuladas no demuestra que el despliegue remoto o la cuota de la cuenta funcionen.

## Validación del servicio publicado

El 8 de diciembre de 2026 se comprobó el servicio real por HTTPS con una sesión existente de la aplicación y la ilustración de incendio incluida en el proyecto. Gemini devolvió HTTP 200, un resumen y cuatro acciones. Las solicitudes sin sesión y con sesión inválida devolvieron HTTP 401, sin consumir consultas al proveedor. No se crearon usuarios ni se modificaron datos PostgreSQL.

En el TECNO KJ6 se instaló la actualización conservando los datos y se verificó la representación de la respuesta remota, también con la conexión móvil LTE del teléfono. La prueba completa finalizó correctamente con cuatro acciones y 1561 tokens del proveedor. El control para ampliar indicaciones largas también contempla los TextView seleccionables que conservan más de tres líneas sin informar elipsis. La ampliación y contracción se comprobaron con texto controlado, independientemente de la consulta real a Gemini.

El backend cuenta con 17 pruebas automatizadas aprobadas. Android compila y Lint informa cero errores y 90 advertencias en el conjunto del proyecto. El APK contiene la dirección pública, pero no contiene el campo GEMINI_API_KEY ni la clave del proveedor. El plan gratuito puede sufrir esperas de arranque o fallos transitorios de conexión; no garantiza disponibilidad continua.

## Catálogo de riesgos

La consulta de los tres riesgos y su respaldo local son independientes del análisis fotográfico y no se alteran con esta integración. El catálogo conserva la revisión del 17 de noviembre. La sincronización de la base publicada en Render que estaba pendiente debe revisarse por separado; no se ejecutan migraciones ni se modifican datos PostgreSQL en esta tarea.
