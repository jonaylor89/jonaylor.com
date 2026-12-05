import { expect, test } from "@playwright/test";

test.describe("Inline link spacing", () => {
	for (const width of [375, 1280]) {
		test(`preserves word spacing and punctuation at ${width}px`, async ({ page }) => {
			await page.setViewportSize({ width, height: 800 });
			await page.goto("/");

			for (const [href, text] of [
				["https://www.youtube.com/@jonaylor89", "Find more on my YouTube channel."],
				[
					"https://cal.com/jonaylor89/30min",
					"Let's grab coffee ☕ - find some time on my calendar",
				],
				["/user-manual", "Curious how I like to collaborate? Read my user manual."],
			]) {
				const paragraph = page.locator(`main p:has(a[href="${href}"])`);
				await expect(paragraph).toHaveText(text);
			}
		});
	}
});
