const { defineConfig } = require("@playwright/test");

module.exports = defineConfig({
  testDir: "./tests",
  use: {
    baseURL: "http://127.0.0.1:8080",
    browserName: "chromium"
  },
  webServer: {
    command: "gradlew.bat :app-service:bootRun",
    cwd: "..",
    url: "http://127.0.0.1:8080",
    reuseExistingServer: !process.env.CI,
    timeout: 120000
  }
});
