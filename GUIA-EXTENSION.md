# Guía: consulta de comprobante por transferencia

Esta extensión agrega una lectura de un movimiento existente; no crea ni modifica transferencias. Mantén las reglas de propiedad, privacidad, ordenamiento, errores y contratos que ya cubren los tests.

## API

1. Añade `GET /api/v1/transferencias/{transferenciaId}` en `RouterRest` y un método delgado en `Handler`. Lee `X-Cliente-Id` de la identidad validada por el gateway; nunca uses un ID de cliente enviado en query o body.
2. Agrega la operación al puerto `TransferRepository`, implementa el SQL en `TransferRepositoryAdapter` y crea el caso de uso en `domain/usecase/transferencia`; conserva las dependencias hacia adentro.
3. Implementa un caso de uso de consulta que pida al repositorio la transferencia y sus dos cuentas. Autoriza al cliente si es titular del origen o del destino; para otro cliente responde 403, y para un ID inexistente responde 404. Decide/documenta no revelar si existe una transferencia ajena si el banco requiere evitar enumeración.
4. Define DTOs de request/response en el punto de entrada, traduce errores con `TransferUseCaseException` y `ResponseCodes`, y añade la documentación OpenAPI a la ruta funcional.
5. Persiste/lee por la clave primaria de transferencia; selecciona solo los campos del comprobante: ID, fecha, monto, GMF, débito total (`monto + gmf`), descripción, estado y contraparte enmascarada. Nunca devuelvas el número completo, saldo o la clave de idempotencia.
6. No recalcules GMF usando reglas actuales ni el cupo actual: el comprobante debe reflejar el valor registrado en la transferencia. Si el contrato necesita total, derívalo de los campos persistidos o persiste el total durante la creación con una migración.

## Pantalla

1. Desde una fila del historial, añade un botón/enlace “Ver comprobante” con nombre accesible que incluya una referencia visible no sensible. Consume el endpoint sin poner números de cuenta completos en la URL o en registros del navegador.
2. Renderiza campos con `textContent`/bindings escapados, contrapartes enmascaradas, estados de carga/error y foco accesible. No vuelvas a mostrar datos que se ocultaron en el formulario. El comprobante debe funcionar también si se abre directamente desde una ruta interna.
3. Conserva los estilos de foco, labels, landmarks, contraste y anuncios de estado; usa la paleta azul/amarilla existente sin incorporar logos; amplía la prueba axe y la prueba funcional de cliente.

## Pruebas y orden de trabajo

- Backend: titular origen autorizado, titular destino autorizado, tercero denegado, transferencia inexistente, campos/fechas/valores correctos y contraparte enmascarada.
- Persistencia: comprobar una transferencia semilla aplicada con su GMF persistido; verificar que la consulta no modifica saldos, cupos ni historial.
- Cliente: abre comprobante desde historial, muestra carga y error, teclado/foco, y asegura que el número completo no aparece en DOM visible ni en el contenido del comprobante.
- Ejecuta `powershell.exe -ExecutionPolicy Bypass -File .\scripts\test.ps1`; agrega datos de prueba aislados y no cambies los tests de GMF, idempotencia o paginación para hacer pasar el nuevo caso.