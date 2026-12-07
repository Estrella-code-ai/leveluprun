# LevelUp Run

App Android personal para registrar entrenamientos de **correr, caminar y senderismo**, con estética anime
y un **Sistema** inspirado en Solo Leveling (nivel, XP, rangos E→S, estadísticas y Misión Diaria).

## Funciones
- **Grabación GPS** en segundo plano directamente del chip GPS: funciona sin datos ni cobertura.
  Auto-pausa, avisos por voz cada km (tiempo, ritmo del km, ritmo medio, pulso y ritmo objetivo).
- **Mapa OpenStreetMap** (osmdroid) con caché de hasta ~600 MB: las zonas vistas se ven sin conexión.
- **Reloj / pulsómetro Bluetooth** genérico (servicio estándar Heart Rate 0x180D, con reconexión automática).
- **Importar** entrenamientos grabados con el reloj: `.FIT`, `.GPX`, `.TCX`. Exportar a `.GPX`.
- **Análisis**: parciales por km, análisis de cualquier tramo (p. ej. del km 2 al 4: tiempo, ritmo,
  velocidad media, pulso, desnivel), gráficas de ritmo/pulso/altitud, zonas de pulso (Karvonen),
  mejores esfuerzos (400 m, 1 km, 5 km, 10 km…), calorías.
- **Plan y ejercicios**: plan "De cero a 10K" (12 semanas), "Mejora tu 10K" y "Media maratón";
  biblioteca de ejercicios de principiante a profesional. Todo editable.
- **Sistema**: XP por actividad, subida de nivel, 3 puntos de estadística por nivel, títulos,
  fatiga, racha, Misión Diaria (flexiones, abdominales, sentadillas y km) que escala con tu rango.
- Avatar y fondo personalizables con tus imágenes de anime favoritas.

## Instalar en el móvil
1. Ve a **Releases** (columna derecha del repositorio) y abre la versión más reciente.
2. Descarga `LevelUpRun-N.apk` desde el móvil.
3. Ábrelo. Si Android lo pide, permite "Instalar apps desconocidas" para tu navegador o gestor de archivos.
4. Al abrir la app acepta los permisos de ubicación y notificaciones.
5. Para que el GPS no se corte con la pantalla apagada: Ajustes de Android → Apps → LevelUp Run →
   Batería → **Sin restricciones**.

Las versiones nuevas se instalan encima de la anterior sin perder datos.

## Compilar
Cada `push` a `main` compila el APK con GitHub Actions (`.github/workflows/build.yml`).
En local: `./gradlew assembleDebug` (necesita Android SDK 34 y JDK 17).
