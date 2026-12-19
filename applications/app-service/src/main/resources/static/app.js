const ACCOUNT_ID = document.body.dataset.accountId;
const CUSTOMER_ID = document.body.dataset.customerId;
const API = "/api/v1";
const form = document.querySelector("#transfer-form");
const destination = document.querySelector("#destination");
const amount = document.querySelector("#amount");
const description = document.querySelector("#description");
const preview = document.querySelector("#preview");
const submitButton = document.querySelector("#submit-button");
const message = document.querySelector("#form-message");
const receipt = document.querySelector("#receipt");
const historyBody = document.querySelector("#history-items");
let nextCursor = null;
let loadingHistory = false;
let pendingTransferKey = null;
let pendingTransferBody = null;

const money = value => new Intl.NumberFormat("es-CO", {
  style: "currency", currency: "COP", maximumFractionDigits: 0
}).format(value);
const uuid = () => crypto.randomUUID();

function showError(field, text) {
  const control = document.querySelector(`#${field}`);
  const error = document.querySelector(`#${field}-error`);
  control.setAttribute("aria-invalid", text ? "true" : "false");
  error.textContent = text;
}

function validate() {
  let valid = true;
  const accountValid = /^\d{10}$/.test(destination.value);
  showError("destination", accountValid ? "" : "Ingresa un número de cuenta de 10 dígitos.");
  if (!accountValid) valid = false;
  const numericAmount = Number(amount.value);
  const amountValid = Number.isSafeInteger(numericAmount) && numericAmount >= 1000 && numericAmount <= 50000000;
  showError("amount", amountValid ? "" : "Ingresa un monto entero entre $1.000 y $50.000.000.");
  if (!amountValid) valid = false;
  const descriptionValid = /^[\p{L}\p{N} .,-]{0,60}$/u.test(description.value);
  showError("description", descriptionValid ? "" : "Usa hasta 60 letras, números, espacios y . , -.");
  if (!descriptionValid) valid = false;
  return valid;
}

function requestBody(simular) {
  return {
    cuentaOrigenId: ACCOUNT_ID,
    numeroCuentaDestino: destination.value,
    monto: Number(amount.value),
    descripcion: description.value || null,
    simular
  };
}

async function postTransfer(body, key) {
  let lastError;
  for (let attempt = 0; attempt < 3; attempt += 1) {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 8000);
    try {
      const response = await fetch(`${API}/transferencias`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "X-Cliente-Id": CUSTOMER_ID,
          "Idempotency-Key": key
        },
        body: JSON.stringify(body),
        signal: controller.signal
      });
      clearTimeout(timeout);
      const data = await response.json();
      if (!response.ok) {
        const error = new Error(data.mensaje || "No fue posible realizar la transferencia.");
        error.field = data.campo;
        error.retryable = false;
        throw error;
      }
      return data;
    } catch (error) {
      clearTimeout(timeout);
      lastError = error;
      if (error.retryable === false || attempt === 2) throw error;
    }
  }
  throw lastError;
}

document.querySelector("#preview-button").addEventListener("click", async () => {
  message.textContent = "";
  receipt.hidden = true;
  if (!validate()) return;
  try {
    const result = await postTransfer(requestBody(true), uuid());
    document.querySelector("#preview-amount").textContent = money(result.monto);
    document.querySelector("#preview-gmf").textContent = money(result.gmf);
    document.querySelector("#preview-total").textContent = money(result.debitoTotal);
    preview.hidden = false;
    submitButton.disabled = false;
  } catch (error) {
    message.textContent = error.message;
    if (error.field) showError(error.field, error.message);
  }
});

form.addEventListener("input", () => {
  pendingTransferKey = null;
  pendingTransferBody = null;
  submitButton.disabled = true;
  preview.hidden = true;
  receipt.hidden = true;
  message.textContent = "";
  validate();
});

form.addEventListener("submit", async event => {
  event.preventDefault();
  if (!validate() || preview.hidden) {
    message.textContent = preview.hidden ? "Calcula el débito total antes de confirmar." : "";
    return;
  }
  const maskedDestination = `XXXXXX${destination.value.slice(-4)}`;
  const button = submitButton;
  if (!pendingTransferKey) {
    pendingTransferKey = uuid();
    pendingTransferBody = requestBody(false);
  }
  button.disabled = true;
  button.textContent = "Procesando…";
  message.textContent = "Estamos procesando tu transferencia.";
  try {
    const result = await postTransfer(pendingTransferBody, pendingTransferKey);
    document.querySelector("#receipt-reference").textContent = `Comprobante: ${result.id}`;
    document.querySelector("#receipt-destination").textContent = `Cuenta destino: ${maskedDestination}`;
    document.querySelector("#receipt-total").textContent = `Total debitado: ${money(result.debitoTotal)}`;
    receipt.hidden = false;
    receipt.focus();
    message.textContent = "";
    pendingTransferKey = null;
    pendingTransferBody = null;
    destination.value = "";
    amount.value = "";
    description.value = "";
    preview.hidden = true;
    await loadHistory(true);
  } catch (error) {
    message.textContent = error.message;
    if (error.field === "numeroCuentaDestino") showError("destination", error.message);
    if (error.field === "monto") showError("amount", error.message);
    if (error.field === "descripcion") showError("description", error.message);
    if (error.retryable === false) {
      pendingTransferKey = null;
      pendingTransferBody = null;
    }
    button.disabled = pendingTransferKey === null;
  } finally {
    button.textContent = pendingTransferKey ? "Reintentar confirmación" : "Confirmar transferencia";
  }
});

function appendHistory(item) {
  const row = document.createElement("tr");
  const date = new Date(item.fecha);
  const cells = [
    ["Movimiento", item.estado === "APLICADA" ? "Aplicada" : item.estado],
    ["Contraparte", item.cuentaContraparte],
    ["Monto", money(item.monto)],
    ["Fecha", new Intl.DateTimeFormat("es-CO", { dateStyle: "medium", timeStyle: "short" }).format(date)]
  ];
  cells.forEach(([label, text], index) => {
    const cell = document.createElement("td");
    if (index === 0) cell.className = "movement";
    cell.dataset.label = label;
    cell.textContent = text;
    row.append(cell);
  });
  historyBody.append(row);
}

async function loadHistory(reset = false) {
  if (loadingHistory) return;
  loadingHistory = true;
  const status = document.querySelector("#history-status");
  const loadMore = document.querySelector("#load-more");
  loadMore.disabled = true;
  status.textContent = "Cargando movimientos…";
  if (reset) {
    historyBody.replaceChildren();
    nextCursor = null;
  }
  const query = new URLSearchParams({ limite: "20" });
  if (nextCursor) query.set("cursor", nextCursor);
  try {
    const response = await fetch(`${API}/cuentas/${ACCOUNT_ID}/transferencias?${query}`, {
      headers: { "X-Cliente-Id": CUSTOMER_ID }
    });
    const page = await response.json();
    if (!response.ok) throw new Error(page.mensaje || "No se pudo cargar el historial.");
    page.items.forEach(appendHistory);
    nextCursor = page.siguienteCursor;
    loadMore.hidden = !nextCursor;
    status.textContent = page.items.length ? "" : "Aún no hay transferencias para mostrar.";
    document.querySelector("#history-count").textContent = `${historyBody.rows.length} movimientos`;
  } catch (error) {
    status.textContent = error.message;
  } finally {
    loadMore.disabled = false;
    loadingHistory = false;
  }
}

document.querySelector("#load-more").addEventListener("click", () => loadHistory());
loadHistory(true);
