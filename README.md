# Banco Cordillera — transferencias internas

Corte vertical local para transferir entre cuentas del banco y consultar un historial paginado. Para ejecutar la aplicación requiere Java 21. Node.js 22.12 o superior solo se necesita para las pruebas de navegador.

## Ejecutar localmente

```powershell
.\gradlew.bat :app-service:bootRun
```

Ese es el único comando para iniciar el proyecto desde la raíz del repositorio. Después abre <http://localhost:8080>. La base local es H2 en `applications/app-service/data/cordillera`; los registros permanecen entre reinicios. Para cambiar el archivo, define `DB_URL` como una URL R2DBC de H2. En modo local, la identidad de gateway predeterminada es `CLI-01` (`local.customer-id` en `application.yaml`); el navegador envía ese identificador y la cuenta de origen `C-001` está configurada en `static/index.html`. No usar este mecanismo local como autenticación de producción.

El API implementa `POST /api/v1/transferencias` y `GET /api/v1/cuentas/{cuentaId}/transferencias`. Usa `X-Cliente-Id` y `Idempotency-Key` según el contrato. La paginación es keyset con cursor; el formulario primero simula y solo aplica al confirmar.

## Arquitectura

El corte conserva las capas de arquitectura limpia de la plantilla: las entidades y el gateway de transferencias viven en `domain/model`; las reglas, cálculos, validaciones y casos de uso en `domain/usecase`; la implementación transaccional R2DBC en `infrastructure/driven-adapters/r2dbc-h2`; y el handler funcional, DTOs HTTP, excepciones traducidas, constantes de respuesta y documentación OpenAPI en `infrastructure/entry-points/reactive-web`. `UseCasesConfig` conecta el caso de uso con el gateway sin acoplar el dominio a Spring ni a SQL.

Swagger UI está disponible en <http://localhost:8080/v3/swagger-ui.html> y el documento OpenAPI en <http://localhost:8080/v3/api-docs>.

## Pruebas automatizadas

La primera vez, instala Playwright y Chromium:

```powershell
Push-Location client
npm.cmd ci
npx.cmd playwright install chromium
Pop-Location
```

Luego ejecuta este único comando desde la raíz para correr las pruebas backend/integración, los tests de cliente y el análisis WCAG 2.2 AA con axe-core en Chromium:

```powershell
powershell.exe -ExecutionPolicy Bypass -File .\scripts\test.ps1
```

El `ExecutionPolicy Bypass` aplica solo a este proceso de PowerShell; no cambia la política de ejecución de Windows.

## Verificación de rendimiento

Genera un historial sintético de 200.000 transferencias para `C-005` y ejecuta la medición GET/POST indicada en el requisito. Los datos se crean solo cuando se habilita expresamente la propiedad:

```powershell
$env:TEST_DATA_ENABLED = "true"
.\gradlew.bat :app-service:bootRun
```

En otra terminal, desde la raíz:

```powershell
node scripts\benchmark.js
```

La carga sintética se borra y regenera al arrancar con `TEST_DATA_ENABLED=true`; no representa un libro contable ni altera saldos. El script mide páginas por cursor y 30 POST con claves únicas, imprime p95 y devuelve error si exceden 300 ms/400 ms en el equipo local. Última medición local: GET p95 **3.170,0 ms** (no cumple 300 ms); POST p95 **35,6 ms** (cumple 400 ms). La consulta usa keyset y evita el coste de `OFFSET`, pero el plan de H2 aún recorrió 190.002 filas para una página de 20 en el conjunto sintético. No se afirma que el umbral GET esté cumplido: se requiere optimizar/validar el plan en el motor destino antes de aceptar esta carga.

La interfaz usa una paleta azul oscuro y amarilla propia de Banco Cordillera; no incorpora logotipos. Los logs de infraestructura omiten cuerpos, números de cuenta, saldos y montos.

## Local en contenedor

```powershell
docker compose up --build
```

Los datos H2 se conservan en el volumen `cordillera-data`. Para revisar supuestos, análisis del incidente y extensiones, consulta `DECISIONES.md`, `INCIDENTE.md`, `RIESGOS.md` y `GUIA-EXTENSION.md`.
