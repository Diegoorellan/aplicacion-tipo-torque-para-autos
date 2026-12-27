# AutoScan Pro
App Android de diagnóstico OBD2 en español, para adaptadores ELM327 Bluetooth clásico y WiFi.

- `core/`: protocolo, códigos, VIN, ficha técnica, cálculos y simulador. Sin Android.
- `app/`: conexión, servicio, pantallas y PDF.
- `tools/gen_dtc.py`: genera el catálogo de códigos (`python3 tools/gen_dtc.py core/src/main/resources`).
- `tools/gen_catalog.py`: genera el catálogo de autos desde la nómina de homologación del 3CV, Subsecretaría de Transportes de Chile.

Compilar: SDK de Android 37.1 y `./gradlew test :app:assembleRelease`. Capturas de las pruebas en `app/build/shots`.

`autoscan.jks` y `keystore.properties` firman la app y no van en git. Sin ellos no se pueden publicar actualizaciones sobre la versión instalada: guárdalos.

El escaneo de módulos (ABS, airbag, carrocería) solo lee. Único comando que cambia algo en el auto: borrar códigos (modo 04), con motor apagado confirmado.
