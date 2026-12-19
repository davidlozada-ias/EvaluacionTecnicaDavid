const { test, expect } = require("@playwright/test");
const AxeBuilder = require("@axe-core/playwright").default;

test("transfer page has no WCAG 2.2 AA axe violations", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "Transferir y consultar" })).toBeVisible();
  const results = await new AxeBuilder({ page })
    .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"])
    .analyze();
  expect(results.violations).toEqual([]);
});

test("validates fields and displays the server's transfer preview", async ({ page }) => {
  await page.route("**/api/v1/cuentas/**", route => route.fulfill({
    json: { items: [], siguienteCursor: null }
  }));
  await page.route("**/api/v1/transferencias", async route => {
    const body = route.request().postDataJSON();
    expect(body.simular).toBe(true);
    await route.fulfill({ json: { monto: 1000, gmf: 0, debitoTotal: 1000 } });
  });
  await page.goto("/");
  await page.getByLabel("Número de cuenta destino").fill("4098761234");
  await page.getByLabel("Monto a transferir (COP)").fill("1000");
  await page.getByRole("button", { name: "Calcular antes de confirmar" }).click();
  await expect(page.getByRole("heading", { name: "Antes de confirmar" })).toBeVisible();
  await expect(page.locator("#preview-total")).toHaveText(/1\.000/);
  await expect(page.getByRole("button", { name: "Confirmar transferencia" })).toBeEnabled();
});
