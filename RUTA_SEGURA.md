# Ruta Segura en RiesgoRA

Se usa durante simulacros supervisados. En una emergencia, sigue la señalización física y las instrucciones del personal responsable. La aplicación desconoce la presencia de humo, daños y otros peligros reales.

## Práctica de mesa

La variante `debug` se instala como **RiesgoRA · Práctica** con el identificador `com.example.ra_app.practica`. El acceso de usuario sigue conectado al servicio habitual. La lectura de señales y el cálculo del recorrido se ejecutan en el teléfono, sin guardar imágenes ni usar GPS.

1. Inicia sesión y abre **Ruta Segura** en la barra inferior. El lector QR de Inicio es independiente.
2. Selecciona un escenario, pulsa **Iniciar simulacro** o la ilustración y autoriza la cámara.
3. Abre las [tarjetas del PDF](docs/Tarjetas-Ruta-Segura.pdf) en otra pantalla o imprímelas. Muestra solo una tarjeta, vertical y de frente. Prueba primero la A. No camines ni instales estas tarjetas en el edificio.
4. Al enfocar el marcador, comprueba el giro, el siguiente punto, los metros del tramo y el total pendiente. Al perder el QR se oculta la flecha. La aplicación solo confirma cambios de posición al identificar otro marcador.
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
5. Generar un QR por punto con el texto exacto `RRA:<plan>:<id>`, sin espacios. Los giros FRENTE, IZQUIERDA, DERECHA y VOLVER se interpretan mirando de frente al marcador vertical. Identificar cada acceso con un marcador distinto si cambia la orientación. Los QR se pueden copiar o mover. Verificar ubicación y orientación antes de cada práctica.
6. Recompilar, revisar todas las rutas con el personal de la institución y probarlas con un teléfono real. Registrar modelo, versión de Android, plan, escenario, resultado y responsable. Confirmar la aprobación antes de distribuir una compilación firmada.

## Verificación técnica

En Android Studio usar JDK 17, SDK 34 y Build Tools 35.0.0. Desde la raíz ejecutar `bash gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` o `gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` en Windows.

Las pruebas de JVM verifican el cálculo y la lectura de imágenes. En el teléfono comprobar permiso denegado y ajustes, orientación de pantalla, poca luz, pérdida de enfoque, QR ajeno, llegada, desvío y bloqueo sin salida. Revisar también inicio de sesión, registro, perfil, análisis y navegación inferior. No se requieren ARCore ni un sensor de ubicación. La flecha se superpone al marcador detectado con CameraX y ZXing. No hay seguimiento continuo entre marcadores.
