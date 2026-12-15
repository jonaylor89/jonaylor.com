import { defineConfig } from "@playwright/test";

export default defineConfig({
	testDir: "./tests",
	webServer: {
		command: "pnpm dev",
		port: 4322,
		reuseExistingServer: !process.env.CI,
	},
	use: {
		baseURL: "http://localhost:4322",
	},
});
