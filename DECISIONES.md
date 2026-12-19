# Registro de decisiones — DS-FS-20261119-gfyr

Inicio: 2026-12-18 17:36:03 -05:00 · Fin de la Parte 1: no quedó registrada en tiempo real · Fin: 2026-12-18 19:05:47 -05:00

## Supuestos

| # | Supuesto | Por qué lo asumí | Qué cambiaría si es falso |
|---|---|---|---|
| S-01 | El header `X-Cliente-Id` llega verificado por gateway; en local se acepta el valor configurado `CLI-01` si falta. | El enunciado delega validación de sesión al gateway y permite fijar su valor localmente. | En despliegue, rechazar header ausente y asegurar que el servicio no sea accesible sin gateway. |
| S-02 | El mes de uso del cupo se calcula por hora Colombia y parte del valor semilla corresponde al mes de arranque. | El cupo es mensual y las operaciones se liquidan en Colombia. | Alinear con fecha contable, calendarios festivos y fuente tributaria oficial del banco. |
| S-03 | Un traslado entre cuentas del mismo cliente no genera GMF ni consume cupo exento, aunque el origen esté marcado exento. | Es regla explícita del glosario. | No aplica sin cambiar el contrato y pruebas del negocio. |
| S-04 | El cursor identifica de manera estable el último `(fecha, id)` consultado. | Se necesita paginar sin offset y resolver empates de fecha. | Cambiar el cursor versionado si el orden del libro cambia. |
| S-05 | La cuenta seleccionada y el cliente fijo del navegador son configuración de desarrollo, no autenticación real. | Se excluyen proveedores reales de autenticación y se permite fijar el cliente localmente. | Integrar sesión del gateway y cargar cuenta desde contexto autenticado. |
| S-06 | El conjunto grande requerido es una cuenta de 200.000 transferencias para medir el peor historial, no la réplica completa de los 2,7 millones de clientes. | El requisito de p95 habla explícitamente de una cuenta con 200.000 filas. | Preparar datos representativos multiempresa y ejecutar pruebas de capacidad en infraestructura homologada. |

## Decisiones

### D-01 Stack y arquitectura existente
- **Tema:** stack | arquitectura
- **Contexto:** La plantilla ya entrega Java 21, Gradle, WebFlux, R2DBC y H2, con módulos de arquitectura limpia.
- **Alternativas consideradas:** Mantener el stack reduce configuración y aprovecha ejecución reactiva; cambiar a Spring MVC/JPA simplificaría ciertas transacciones, pero implicaría rehacer la plantilla; Node/TypeScript habilitaría compartir tipos con web, pero duplica plataforma y dependencias.
- **Decisión:** Mantener Java 21, Gradle, WebFlux y R2DBC; añadir el flujo transferencias al servicio.
- **Por qué:** La evaluación prioriza entrega local en dos horas y ya se dispone de dependencias y convenciones verificables.
- **Consecuencias y trade-offs:** Menos trabajo de arranque; el equipo debe dominar reactive streams y verificar el comportamiento transaccional del driver real.
- **Dónde se ve:** `build.gradle`, `infrastructure/entry-points/reactive-web`, `infrastructure/driven-adapters/r2dbc-h2`.

### D-02 Persistencia local
- **Tema:** datos | operación
- **Contexto:** Se requiere persistir movimientos y poder ejecutar la demo local sin un servicio externo.
- **Alternativas consideradas:** H2 en memoria es rápida, pero se pierde al reiniciar; H2 en archivo conserva datos sin Docker; PostgreSQL se acerca más a producción, pero añade instalación y configuración.
- **Decisión:** H2 R2DBC en archivo local y H2 en memoria para pruebas aisladas.
- **Por qué:** Facilita `bootRun` y persiste entre reinicios; el esquema no vuelve a sobrescribir cuentas ni saldos existentes.
- **Consecuencias y trade-offs:** La persistencia local no acredita compatibilidad de locks, índices ni rendimiento con el motor productivo.
- **Dónde se ve:** `application.yaml`, `application-test.yaml`, `schema.sql`, `docker-compose.yml`.

### D-03 Frontera transaccional y concurrencia
- **Tema:** patrón | seguridad
- **Contexto:** Canales simultáneos pueden gastar el mismo saldo o cupo y un débito sin crédito sería un error financiero.
- **Alternativas consideradas:** Leer saldo y escribir luego en operaciones separadas es simple, pero permite carreras; bloqueo optimista exigiría versión/reintentos; transacción con locks y condición de saldo hace la escritura atómica.
- **Decisión:** En una transacción, bloquear origen y destino en orden determinístico, recalcular GMF con cupo vigente y hacer débito condicional, crédito e inserción del movimiento.
- **Por qué:** El débito total nunca puede dejar saldo negativo y GMF requiere observar un cupo exento actualizado al momento de aplicar.
- **Consecuencias y trade-offs:** Reduce inconsistencias, pero locks prolongados y deadlocks deben medirse en el motor del banco; H2 solo valida el flujo básico.
- **Dónde se ve:** `TransferUseCase.createApplication`, `TransferRepositoryAdapter.applyAtomically`, `TransactionalOperator`, esquema `cuentas`.

### D-04 Liquidación del GMF
- **Tema:** datos | patrón
- **Contexto:** La tarifa y el cupo exento tienen impacto tributario y no admiten números de coma flotante.
- **Alternativas consideradas:** `double` o decimal flotante facilita tasas, pero puede introducir error; aritmética entera permite pesos exactos; redondeo hacia abajo o bancario no coincide con regla especificada.
- **Decisión:** Calcular con enteros `roundHalfUp(base * 4 / 1000)`; transferencias propias exentas de GMF y cupo; usar primero el remanente mensual de la cuenta exenta.
- **Por qué:** Cumple pesos enteros y mitad hacia arriba; se recalcula de nuevo dentro del lock al aplicar.
- **Consecuencias y trade-offs:** El preview no reserva saldo/cupo y puede diferir si hay movimientos concurrentes; el comprobante definitivo contiene el importe aplicado.
- **Dónde se ve:** `TransferUseCase.calculateGmf`, periodo `mes_exento`, pruebas de transferencias.

### D-05 Idempotencia de transferencia
- **Tema:** seguridad | patrón
- **Contexto:** La app puede reintentar después de perder conexión y generar un segundo débito.
- **Alternativas consideradas:** Confiar en que el cliente no reintente es inseguro; guardar solo la clave no detecta cuerpos distintos; clave única más huella y respuesta permite identificar intención y reproducir resultado.
- **Decisión:** Exigir UUID, guardar huella SHA-256 del cuerpo y campos de la respuesta en la misma transacción; misma clave/cuerpo devuelve comprobante persistido; distinto cuerpo devuelve 409.
- **Por qué:** Unicidad en base y transacción hacen la clave efectiva también entre solicitudes simultáneas; la interfaz conserva la clave en reintentos.
- **Consecuencias y trade-offs:** El prototipo no purga claves luego de 24 horas; se debe definir retención y depuración segura en operación.
- **Dónde se ve:** tabla `idempotencia`, `TransferUseCase`, `TransferRepositoryAdapter`, `static/app.js`.

### D-06 Consulta keyset e índices
- **Tema:** rendimiento | patrón
- **Contexto:** En el incidente, `OFFSET 119900` leyó 120.000 filas para retornar 100 pese a existir un índice.
- **Alternativas consideradas:** Corregir/duplicar el índice no elimina el recorrido del offset; limitar el máximo reduce una solicitud, pero no el costo de página profunda; keyset por `(fecha,id)` permite continuar desde el último registro leído.
- **Decisión:** Paginación descendente por cursor y límite 1–50; una clave de orden lexicográfica `(fecha, id)` persistida permite buscar desde el último movimiento e índices separados por cuenta en ambas direcciones.
- **Por qué:** Evita profundidades arbitrarias y ofrece orden estable cuando varias transferencias comparten fecha.
- **Consecuencias y trade-offs:** El cursor actual es Base64URL, no cifrado ni firmado; producción puede firmarlo. La medición local posterior dio GET p95 de 3.170 ms; el SQL equivalente en H2 reportó 190.002 filas recorridas para una página de 20. Por tanto, keyset corrige el coste propio de `OFFSET`, pero este adaptador H2 no cumple el umbral local y requiere corregir/verificar su plan antes de afirmar capacidad.
- **Dónde se ve:** `TransferUseCase.history`, `TransferRepositoryAdapter`, `history_key` e índices en `schema.sql`, `scripts/benchmark.js`.

### D-07 Interfaz
- **Tema:** diseño | accesibilidad
- **Contexto:** Se necesita entregar una pantalla de un flujo sin introducir una plataforma front-end o alta fidelidad.
- **Alternativas consideradas:** React/Vue entregan estructura de componentes pero añaden build y dependencias; HTML/CSS/JS nativos sirven el corte sin bundler; un formulario sin preview sería más simple, pero omite confirmación informada.
- **Decisión:** Página estática accesible, responsive, con simulación antes de confirmar, comprobante, historial bajo demanda y mensajes por campo; paleta azul oscuro y amarillo para Banco Cordillera, sin logotipos.
- **Por qué:** Un solo formulario y dos vistas de datos cubren el corte con mínimo código descargado; etiquetas, foco y estados están presentes.
- **Consecuencias y trade-offs:** La cuenta local está fijada en el HTML; producción debe derivarla de sesión confiable. Pruebas automáticas axe no sustituyen lector de pantalla ni verificación manual en Firefox/Edge.
- **Dónde se ve:** `static/index.html`, `styles.css`, `app.js`, pruebas `client/tests`.

### D-08 Reintentos de la interfaz
- **Tema:** seguridad | UX
- **Contexto:** La red móvil falla y una confirmación sin respuesta no permite inferir si se aplicó.
- **Alternativas consideradas:** No reintentar evita duplicados, pero fuerza al cliente a adivinar; nueva clave por reintento puede duplicar; mismo UUID permite devolver la respuesta original.
- **Decisión:** Timeouts de 8 s, máximo dos reintentos automáticos y misma clave/cuerpo; después de agotar intentos, habilitar reintento manual con la misma intención.
- **Por qué:** El requisito expresa hasta dos reintentos y la idempotencia es la autoridad para resolver resultado ambiguo.
- **Consecuencias y trade-offs:** El usuario puede esperar hasta 24 s; cambios al formulario descartan la clave y requieren nuevo preview.
- **Dónde se ve:** `static/app.js`, `TransferUseCase`, `TransferRepositoryAdapter`, pruebas idempotentes.

### D-09 Protección de datos
- **Tema:** seguridad
- **Contexto:** No deben registrarse cuentas completas o saldos; el historial y comprobante muestran cuentas de terceros.
- **Alternativas consideradas:** Enmascarar solo en front deja riesgo en API; enmascarar en servidor reduce exposición para todos los clientes; logs de cuerpo facilitan depuración pero retienen datos sensibles.
- **Decisión:** API retorna contraparte como `XXXXXX` más últimos cuatro; el campo de captura es `password`; no se registran datos transaccionales ni se devuelven saldos.
- **Por qué:** Minimiza exposición desde backend hasta renderizado y evita divulgar información operativa.
- **Consecuencias y trade-offs:** Entrada enmascarada visualmente y logs menos detallados; agregar observabilidad con IDs correlacionables no sensibles.
- **Dónde se ve:** `TransferUseCase.history`, `TransferHistoryItemDto`, `static/index.html`, `SecurityHeadersConfig`.

### D-10 Pruebas y no funcionales
- **Tema:** pruebas | rendimiento
- **Contexto:** Calidad exige reglas de dominio, historial de 200.000 filas, p95 y revisión automática de accesibilidad.
- **Alternativas consideradas:** Pruebas unitarias solas no prueban SQL ni HTTP; integración WebTestClient comprueba API y persistencia; benchmark repetible separa tiempos de arranque; axe detecta categorías WCAG automatizables.
- **Decisión:** Tests de integración backend, Playwright+axe para pantalla y script p95 con dataset sintético grande; `scripts/test.ps1` ejecuta la suite automatizada en una invocación y `scripts/benchmark.js` mide explícitamente el p95.
- **Por qué:** Verifica comportamiento real de API, aislamiento de tests, una ruta de usuario y umbrales solicitados.
- **Consecuencias y trade-offs:** La medición de esta ejecución fue GET p95 3.170,0 ms (falla el umbral de 300 ms) y POST p95 35,6 ms (cumple 400 ms). El script termina con error si el requisito no se cumple. No se oculta el resultado ni se considera aprobada la capacidad; además, no ejecuta carga concurrente de nómina ni reemplaza validación manual.
- **Dónde se ve:** `TransferApiTest`, `client/tests/accessibility.spec.js`, `scripts/benchmark.js`, `scripts/test.ps1`.

### D-11 Lo que decidí no hacer
- **Tema:** alcance | operación
- **Contexto:** La evaluación limita endpoints, pantallas y entidades; operación local y auth externa real están fuera de alcance.
- **Alternativas consideradas:** Añadir extractos, reversos, roles, proveedores reales y despliegue cloud acercaría al banco, pero haría incompleto el corte central; documentar guía permite seguir el desarrollo sin simular requisitos.
- **Decisión:** No crear exportación mensual, endpoint de comprobante, autenticación de proveedor, reversos, pantalla de administración, motor tributario externo ni infraestructura cloud.
- **Por qué:** No están solicitados como parte del único corte; se documentan límites y próximo diseño en riesgos/guía.
- **Consecuencias y trade-offs:** Entrega funcional local, no producción bancaria; el motor H2, configuración local y límites operativos requieren reemplazo antes de despliegue productivo.
- **Dónde se ve:** `INCIDENTE.md`, `RIESGOS.md`, `GUIA-EXTENSION.md`, README.

### D-12 Límites de arquitectura limpia y contratos HTTP
- **Tema:** arquitectura | patrón | seguridad
- **Contexto:** La plantilla organiza el servicio en módulos de modelo, casos de uso, adaptadores y puntos de entrada; un servicio HTTP con SQL y reglas de negocio mezclados dificultaría probarlo y extenderlo.
- **Alternativas consideradas:** Mantener toda la lógica en el handler reduciría archivos, pero acoplaría el dominio a WebFlux y R2DBC; mover entidades y reglas a modelo/caso de uso y dejar SQL y DTOs en sus adaptadores conserva dependencias hacia adentro.
- **Decisión:** `Account` y `Transfer` son entidades del dominio; `TransferRepository` es el puerto; `TransferUseCase` contiene reglas y coordinación; `TransferRepositoryAdapter` implementa persistencia/atomicidad; `Handler` mapea DTOs y errores HTTP. Las respuestas y códigos se tipan mediante DTOs y constantes; OpenAPI describe las dos rutas.
- **Por qué:** Sigue la arquitectura existente de la plantilla y permite probar reglas sin exponer tipos de infraestructura en el dominio.
- **Consecuencias y trade-offs:** Hay más tipos y mapeos que en un servicio monolítico, pero cada capa tiene una responsabilidad y el caso de uso queda aislado de SQL y HTTP.
- **Dónde se ve:** `domain/model`, `domain/usecase/transferencia`, `infrastructure/driven-adapters/r2dbc-h2/transferencia`, `infrastructure/entry-points/reactive-web/api`, `UseCasesConfig`.

### D-13 Trazabilidad sin registrar datos financieros sensibles
- **Tema:** seguridad | operación
- **Contexto:** Se necesitan logs backend útiles para detectar errores sin incluir números de cuenta completos, saldos, montos ni datos de solicitud.
- **Alternativas consideradas:** Registrar cuerpos y parámetros simplifica depuración, pero expone datos; no registrar nada reduce exposición, pero hace invisibles fallas y resultados de solicitudes.
- **Decisión:** Loguear eventos y resultado, referencia de transferencia, cantidad de registros y códigos de error; no registrar payloads, encabezados, cuenta, saldo, monto ni mensajes de excepciones del driver.
- **Por qué:** Mantiene trazabilidad del flujo en las capas de entrada y persistencia sin reproducir datos financieros en logs.
- **Consecuencias y trade-offs:** Para diagnósticos de base de datos se requiere correlación por referencia y métricas; no se conserva SQL ni parámetros en logs de aplicación.
- **Dónde se ve:** `Handler`, `TransferRepositoryAdapter`.

## Lo que dejé fuera y por qué

- Exportación mensual: el incidente muestra que una descarga síncrona grande no es segura; requiere diseño asíncrono y controles separados.
- Comprobante consultable: es la extensión descrita en `GUIA-EXTENSION.md`, no uno de los dos endpoints del corte.
- Autenticación real, administración, reversos y otros tipos de movimiento: fuera del contrato; el gateway se simula localmente.
- Reproducción del volumen total de producción y perfil de carga paralelo de nómina: el conjunto solicitado de 200.000 filas mide paginación en un equipo, no sustituye un test de capacidad.
- Retención/limpieza de idempotencia, reconciliación GMF, auditoría tributaria y telemetría operacional: pendientes antes de producción.

## Si tuviera más tiempo

Probar locks y carreras con múltiples clientes y el motor de base de datos del banco; verificar p95 bajo concurrencia y plan de consulta; firmar cursor; probar reversión/recuperación y controles de retención idempotente; completar axe/teclado manual, lectores de pantalla y Chrome/Edge/Firefox; modelar exportaciones con trabajo asíncrono y reconciliación contable.