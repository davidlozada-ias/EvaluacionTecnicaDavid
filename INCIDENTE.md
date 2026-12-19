# Incidente del historial de Banca Empresas

## Cronología y causalidad

| Hora | Evidencia | Interpretación |
|---|---|---|
| 08:00–08:00:05 | Líneas 01–03: base en 12/50 conexiones y CPU 18%; el cliente inicia la descarga con cuatro solicitudes paralelas. La primera página demora 58 ms. | El incidente no empieza con una base saturada ni con una consulta lenta inicial. |
| 08:00:41 | Líneas 04–06: página 600 demora 2.410 ms; `OFFSET 59900` lee 60.000 filas para devolver 100. El plan usa el índice ya existente. | El costo crece con la profundidad: el motor recorre y descarta filas antes de entregar cada página. |
| 08:02:10 | Líneas 07–08: página 1.200 demora 6.120 ms y lee 120.000 filas. | Evidencia de crecimiento aproximadamente proporcional a la profundidad del offset. |
| 08:02:52–08:03:04 | Líneas 09–12: la interfaz dispara páginas 1.450 y 1.451 en paralelo, agota su timeout y reintenta; el API termina una solicitud cuando el cliente ya cerró. | La descarga paralela y los reintentos multiplican consultas costosas, incluso cuando el usuario ya no espera la respuesta. |
| 08:03:30–08:05:02 | Líneas 13–18: conexiones suben a 41/50; llegan a 50/50 con 37 en espera; lotes reciben 503. Una consulta distinta tarda 5.230 ms, de los que 5.190 ms son espera de conexión y solo 40 ms de consulta. | La saturación del pool es consecuencia de solicitudes lentas concurrentes; otros canales quedan en cola. |
| 08:05:09–08:07:10 | Líneas 19–24: GC pausa 310 ms con heap al 71%; se propone un índice, pero hay un índice válido y 31 consultas costosas usan offsets superiores a 100.000. | GC no explica la duración; crear el índice propuesto no elimina el costo de descartar decenas o cientos de miles de filas. |
| 08:12–08:23 | Líneas 25–29: se duplica CPU de base, persiste la saturación, se deshabilita la descarga y luego CPU/conexiones se normalizan. | Más CPU no resuelve el patrón algorítmico; retirar la carga sí. |
| 08:40 | Línea 30: 214 lotes rechazados con 503 y 1.380 transferencias reenviadas por empresas. | Impacto de disponibilidad y riesgo de reenvío duplicado en un flujo de alto volumen. |

## Hipótesis descartadas

- **Falta de índice por cuenta y fecha:** descartada por la línea 23, que muestra `ix_transf_cuenta_fecha (cuenta_id, fecha DESC)` válido desde 2025. Las líneas 05–06 y 08 muestran que ese índice se usa, pero el `OFFSET` fuerza a leer filas previas.
- **Pico de consultas como causa independiente:** descartado como causa raíz por las líneas 02 y 14: el pico sigue a descargas iniciadas por dos usuarios; la línea 24 atribuye 31 consultas costosas a páginas con `OFFSET > 100000`. La concurrencia es el amplificador y causa inmediata de agotamiento del pool.
- **Pausa de GC o falta de heap:** descartada por la línea 19: una pausa de 310 ms no explica demoras de 2,4–10,8 s ni consultas de varios minutos; heap al 71%.
- **Falla de red como causa raíz:** los timeouts de cliente de la línea 09 son reales, pero las líneas 05–08 y 11 muestran que la consulta en servidor también tarda segundos. Reintentar tras el timeout incrementa la carga.
- **Capacidad insuficiente de CPU como causa primaria:** la escala de 8 a 16 vCPU de la línea 25 no evita que el pool continúe lleno en la línea 26; el patrón de consulta y la descarga paralela permanecen.

## Causa raíz y capa

La causa raíz es **paginación por desplazamiento profundo** en la capa de consulta/API: cada página vuelve a recorrer las filas previas (`O(offset + límite)`). La interfaz de Banca Empresas convierte la exportación del mes en muchas páginas paralelas y reintenta las que exceden 10 segundos; esa estrategia amplifica el costo hasta agotar conexiones y afectar otros canales. No era una ausencia de índice, sino un contrato y patrón de acceso que se degradan con el volumen empresarial.

## Prevención en este corte y brechas

La consulta nueva no recibe `pagina`/`OFFSET`: usa cursor opaco `(fecha, id)` descendente, una `history_key` ordenable persistida e índices separados por cuenta de origen/destino. El límite se valida entre 1 y 50. La pantalla carga 20 movimientos y solo pide la siguiente página al activar “Cargar más”; no intenta descargar el mes completo. Los reintentos de confirmación de transferencias están limitados a dos y reutilizan la misma clave idempotente. Sin embargo, la medición local con 200.000 filas dio GET p95 de 3.170 ms; el plan de H2 recorrió 190.002 filas para 20 resultados. Por ello, el corte evita la amplificación por `OFFSET`, pero **no demuestra todavía** cumplir el p95 requerido: falta optimizar/verificar el motor y el plan de ejecución.

El corte **no implementa exportación mensual**, tareas de extracción asíncrona, rate limiting, pool tuning, alarmas ni coordinación de cargas de nómina. El p95 medido localmente falla el objetivo de GET, así que no debe habilitarse como solución de alto volumen hasta optimizar la consulta y repetir la medición en el motor objetivo. El índice del esquema H2 local no sustituye pruebas de capacidad sobre producción. Antes de soportar extractos de 420.000 movimientos, el equipo debe diseñar una exportación asíncrona con límites y control de concurrencia.