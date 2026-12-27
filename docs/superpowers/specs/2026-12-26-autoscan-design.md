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
Escritura/programación de módulos; ABS/airbag propietarios; cuentas, anuncios, pagos.
## Reglas
El VIN solo se envía a vPIC para consultar la ficha, con aviso. Los valores estimados se rotulan como estimados. Nunca mostrar datos demo como reales.
