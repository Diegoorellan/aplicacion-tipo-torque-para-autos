# AutoScan Pro: diseño aprobado
**Para qué:** app Android personal de diagnóstico OBD2, calidad premium, en español. Equipo: Galaxy S26 Ultra + ELM327 barato (posible clon).
## Enfoques
1. Nativa Kotlin/Compose: Bluetooth estable, grabación en segundo plano. **Elegida por el usuario.**
2. Flutter: serviría para iPhone, capa extra en Bluetooth.
3. Web: poco confiable con Bluetooth clásico.
## Alcance
- Conexión Bluetooth clásico (SPP), WiFi y modo demo. Tolerar clones (comandos AT faltantes, NO DATA, tramas cortadas).
- Tablero configurable, temas, medidores animados, gráficos, alertas, HUD reflejado. Solo PIDs soportados.
- DTC confirmados/pendientes/permanentes, explicación, gravedad, causas, primer paso; cuadro congelado.
- Borrado: confirmación, motor apagado (RPM=0) con contacto, copia previa, aviso de monitores.
- Garaje: varios autos, foto, historial de fallas, mantenciones con recordatorio.
- Información del auto COMPLETA (énfasis del usuario): VIN, ficha técnica máxima posible desde vPIC, decodificación local de respaldo, datos de la ECU, edición manual.
- Viajes: grabación con pantalla apagada, consumo estimado, CSV; 0-100; potencia/torque estimados.
- Informe PDF para compartir. Consola avanzada de solo lectura.
## No objetivos
Escritura/programación de módulos; cuentas, anuncios, pagos.
## Reglas
El VIN solo se envía a vPIC para consultar la ficha, con aviso o con el permiso que se pide una vez. Los valores estimados se rotulan como estimados. Nunca mostrar datos demo como reales.
## Versión 2.0 (aprobada el 27-12-2026)
- **Escaneo completo:** consulta por dirección cada módulo de la marca y muestra sus fallas. Solo lectura: `3E00`, sesión (`1003`/`1081`/`10C0`), `19020D`, `1800FF00`, `17FF00`. Exige RPM y velocidad confirmadas en 0, CAN de 11 bits, y restaura el adaptador al terminar.
- Un módulo que no responde, rechaza o llega cortado nunca se muestra como "sin fallas".
- Direcciones en `ModuleMap`, contrastadas con opendbc y arduino-psa-diag; las que no, se rotulan "probable".
- Autopruebas (modo 06), gráficos comparados con eje de tiempo común, sesiones grabadas, comparación antes/después (solo sistemas leídos en ambos escaneos), informe por sistema, prueba del adaptador y registro técnico sin VIN.
- Diseño sobrio: tono neutro, tablas compactas, color solo para avisos.
- Límite conocido: en muchos PSA los módulos de carrocería y chasis están en los pines 3 y 8, fuera del alcance de un ELM327 común.
- Fuera de alcance: programar módulos o llaves y borrar fallas de airbag, ABS u otros módulos.
## Versión 2.1 (pedido del 27-12-2026: "que detecte por VIN, y no manual")
- El VIN se busca al conectar por `0902`, `22F190`, `1A90` y `2181`, en el motor y, con el motor apagado, en otros módulos. Se rinde al primer silencio del adaptador.
- `Identify` reconoce sin internet solo patrones comprobados; el resto se consulta en vPIC con un permiso único.
- Solo se pregunta lo que el VIN no trae (caja de cambios). Nunca se reemplaza lo que la persona escribió o eligió.

## Versión 2.2 (prueba real en un Nissan con motor por ISO 9141-2)
- En Nissan con motor por ISO 9141-2 o KWP, el escaneo completo prueba además los módulos por CAN (`ATSP6`) y luego reconecta con el motor. Mismas consultas de solo lectura.
- No se barren direcciones por la línea K: no hay una fuente pública confiable con las de Nissan.
- El título dice qué se revisó y el airbag y el ABS sin leer aparecen como "No revisado".

## Versión 3.0 (pedido: "más profesional, moderna")
- Color de acción único: azul de testigo. Verde, ámbar y rojo solo avisan.
- Pieza propia: tacómetro de barras que crecen hacia la zona roja (tablero, portada, ícono). Al conectar hace un barrido, como las agujas al dar el contacto.
- Sin conexión, el tablero es una portada con el estado del auto. El diagnóstico abre con un veredicto que dice qué no se revisó.
- Dos radios (`Round` contiene, `Touch` se toca). Menú por grupos.
