# Ruta Segura en RiesgoRA

Se usa durante simulacros supervisados. En una emergencia, sigue la señalización física y las instrucciones del personal responsable. La aplicación desconoce la presencia de humo, daños y otros peligros reales.

## Práctica de mesa

La variante `debug` se instala como **RiesgoRA · Práctica** con el identificador `com.example.ra_app.practica`. La lectura de señales, el cálculo del recorrido y la RA se ejecutan en el teléfono. El acceso a la cuenta y el análisis fotográfico de Render conservan su conexión al servicio habitual.

1. Pulsa **Abrir Ruta Segura sin conexión** en la pantalla de acceso o abre **Ruta Segura** desde la barra inferior de la cuenta. El lector QR de Inicio es independiente.
2. Selecciona un escenario. En un [equipo compatible con ARCore](https://developers.google.com/ar/devices/), activa **Realidad aumentada 3D con ARCore**. La primera instalación o actualización de Servicios de Google Play para RA puede requerir internet. Pulsa **Iniciar simulacro** o la ilustración y autoriza la cámara.
3. Abre las [tarjetas del PDF](docs/Tarjetas-Ruta-Segura.pdf) en otra pantalla o imprímelas. Muestra una tarjeta a la vez. Para comprobar el anclaje 3D, pon el marcador vertical sobre una superficie fija y con textura alrededor. Prueba primero la A y mueve suavemente el teléfono desde el mismo lugar. No camines ni instales estas tarjetas en el edificio.
4. Al enfocar el marcador, comprueba el giro, el siguiente punto, los metros del tramo y el total pendiente. En RA 3D, la señal con volumen permanece en la superficie detectada al mover la cámara mientras ARCore mantenga el seguimiento. En la guía compatible se oculta la flecha al perder el QR. En ambos modos se confirma un nuevo punto al leer su marcador.
5. Cierra el recorrido para reiniciar los bloqueos antes de probar otro caso.

| Escenario desde A | Tarjetas esperadas | Distancia ficticia |
| --- | --- | --- |
| Sismo | A → B → D | 11 m |
| Incendio | A → B → C → D | 16 m |
| Inundación | A → B → C → E | 18 m |
| Sismo con A–B bloqueado | A → C → D | 19 m |

Con el marcador enfocado, pulsa **Tramo bloqueado** para excluir el tramo que se muestra, en ambos sentidos, durante esa sesión y solo en ese dispositivo. Al volver a enfocar el marcador, la app muestra la alternativa. Si también se bloquea A–C desde A, debe aparecer **Sin ruta disponible**. El cálculo utiliza Dijkstra sobre las conexiones permitidas para cada escenario. Una lectura inesperada vuelve a calcular desde el nuevo punto.

## Incorporación de un plan institucional

La variante `release` excluye las tarjetas de práctica. Sin un plan válido el inicio del recorrido queda desactivado. La validación técnica del archivo no acredita su aprobación ni la seguridad del edificio.

1. Obtener el plano y los recorridos autorizados por el responsable de seguridad. Confirmar en sitio aulas, cruces, pasillos, salidas, zonas restringidas, distancias y puntos de encuentro por escenario.
2. Crear `app/src/main/assets/plan_evacuacion.json` con la estructura de `app/src/debug/assets/laboratorio.json`. Asignar al plan un código nuevo para cada revisión. El identificador LAB01 está reservado para la práctica. Con el archivo institucional presente, debug también prueba el plan institucional. Un archivo inválido bloquea el recorrido.
3. Registrar cada punto con `id`, `nombre` y `metas`. Usar una lista vacía para un punto de paso. Una meta incluye únicamente los escenarios para los que está autorizada. Los códigos de plan y punto admiten 1 a 32 caracteres entre A–Z, 0–9, guion y guion bajo.
4. Definir cada tramo en sentido único con `de`, `a`, `metros` enteros positivos, `giro` y `escenarios`. Se aceptan SISMO, INCENDIO e INUNDACION. Excluir tramos que atraviesen zonas de riesgo para ese escenario. Un sentido inverso requiere su propio registro y su propio giro.
5. Generar un QR por punto con el texto exacto `RRA:<plan>:<id>`, sin espacios. Los giros FRENTE, IZQUIERDA, DERECHA y VOLVER se interpretan mirando de frente al marcador vertical. Usar SUBIR o BAJAR únicamente en un tramo autorizado entre niveles. Identificar cada acceso con un marcador distinto si cambia la orientación. Los QR se pueden copiar o mover. Verificar ubicación y orientación antes de cada práctica.
6. Recompilar, revisar todas las rutas con el personal de la institución y probarlas con un teléfono real. Registrar modelo, versión de Android, plan, escenario, resultado y responsable. Confirmar la aprobación antes de distribuir una compilación firmada.

## Lectura local de letreros

El modelo preentrenado de [ML Kit para escritura latina](https://developers.google.com/ml-kit/vision/text-recognition/v2/android) viene incluido en el APK. Lee texto como **Salida**, **Escaleras**, **Extintor**, **Patio**, **Aula**, **Terraza** y **Punto de encuentro**. La identificación corresponde al texto visible. Los giros, restricciones y destinos proceden siempre del plan del simulacro. La lectura de un letrero no se usa para identificar objetos sin texto ni para evaluar si una zona es segura.

## Verificación técnica

En Android Studio usar JDK 17, SDK 34 y Build Tools 35.0.0. Desde la raíz ejecutar `bash gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` o `gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` en Windows.

Las pruebas de JVM verifican el cálculo, la lectura de códigos y la clasificación del texto de letreros. En el teléfono comprobar permiso denegado y ajustes, modo avión, orientación de pantalla, poca luz, pérdida de enfoque, QR ajeno, llegada, desvío y bloqueo sin salida. En un equipo compatible con ARCore comprobar que la flecha mantenga su posición al desplazar la vista y que desaparezca al perder seguimiento. La guía con CameraX está disponible en equipos sin ARCore. No se usa GPS ni se recuperan mapas de la nube.

## Prueba espacial sin mapa

En Práctica, antes del primer QR, mueve suavemente el teléfono desde un mismo sitio con buena luz.
Toca una superficie con textura visible. La flecha azul DEMO SIN RUTA comprueba el anclaje,
sin indicar una salida. Desplaza la cámara lateralmente y comprueba si la señal queda en el mismo
punto. Otro toque cambia la ubicación. Leer un QR sustituye la demostración por la señal del plan.
En horizontal el frente se orienta alejándose del teléfono al tocar. Es una representación de mesa.
El ancla se pierde al interrumpir el seguimiento o cerrar la sesión. Reinicia el simulacro para repetir la demo.
En un plan institucional solo se permite anclaje automático al marcador.

## Clasificación visual experimental opcional

El APK base incluye OCR. El clasificador adicional usa gradientes de un recorte central de 32 × 32
en gris y un centroide por clase. Puede confundir escenas y no localiza objetos. Una predicción
nunca activa alarmas, cambia giros ni certifica sitios seguros. Solo para evaluación académica.

En una carpeta externa al proyecto prepara train y val, cada una con las seis subcarpetas
pasillo, aula, extintor, incendio, senal_zona_segura y otro. Usa fotos JPG o PNG ya orientadas,
sin personas identificables, con variedad de iluminación y ejemplos distintos por lugar o sesión
para validación. Para incendio usa material autorizado ya disponible. No generes fuego.
La clase senal_zona_segura representa únicamente el cartel. Desde PowerShell con JDK 17:

```powershell
$env:RA_FOTOS = 'C:\DatosRA'
.\gradlew.bat :app:testDebugUnitTest --tests '*EscenasTest.entrenar' --rerun-tasks --max-workers=2
Get-Content "$env:RA_FOTOS\validacion.txt"
```

Revisa por clase las confusiones y rechazos en validacion.txt. Si procede evaluar en el móvil,
copia escenas.txt de esa carpeta a app/src/main/assets y recompila con
`.\gradlew.bat assembleDebug`. El texto reconocido tiene prioridad. Retira el archivo para
desactivar la clasificación. No distribuyas el modelo sin evaluación independiente.
