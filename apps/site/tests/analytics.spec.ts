import { expect, test } from "@playwright/test";

for (const path of ["/", "/blog", "/projects", "/links"]) {
	test(`loads outbound-link analytics on ${path}`, async ({ page }) => {
		// Never send test traffic to the production analytics property.
		await page.route("https://plausible.io/**", (route) => route.abort());
		await page.goto(path);

		const analytics = page.locator('script[data-domain="jonaylor.com"]');
		await expect(analytics).toHaveCount(1);
		await expect(analytics).toHaveAttribute(
			"src",
			"https://plausible.io/js/script.outbound-links.js"
		);
		await expect(analytics).toHaveAttribute("defer", "");
	});
}
