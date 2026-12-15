import { goeschelBins } from "@jonaylor/goeschel/bins";
import { expect, test } from "@playwright/test";
import { shortlinks } from "../src/shortlinks";
import worker from "../src/worker";

// The storefront lives at goeschelboard.jonaylor.com (apps/goeschelboard); this site keeps the
// blog post, the paper and the redirects.
const storefront = "https://goeschelboard.jonaylor.com";
const postPath = "/blog/i-built-a-galton-board-for-the-80-20-rule";
const youtubeId = "NZP_k-Q90Nw";
const assets = { ASSETS: { fetch: async () => new Response("asset", { status: 200 }) } };

test.beforeEach(async ({ page }) => {
	await page.route("https://plausible.io/**", (route) => route.abort());
});

test.describe("Goeschel Board blog post", () => {
	test("links to the storefront, the paper and the video", async ({ page }) => {
		await page.goto(postPath);
		await expect(page.locator(`a[href="${storefront}"]`).first()).toBeVisible();
		await expect(page.locator('a[href="/goeschel-board/paper.pdf"]').first()).toBeVisible();
		await expect(page.locator("main iframe").first()).toHaveAttribute(
			"src",
			`https://www.youtube.com/embed/${youtubeId}`
		);

		const pdf = await page.request.get("/goeschel-board/paper.pdf");
		expect(pdf.status()).toBe(200);
		expect(pdf.headers()["content-type"]).toContain("application/pdf");
	});

	test("is listed on /projects", async ({ page }) => {
		await page.goto("/projects");
		await expect(page.locator(`main a[href="${storefront}"]`)).toHaveText("Goeschel Board");
	});
});

test.describe("Goeschel redirects", () => {
	test("jnay.me/goeschel goes to the storefront", async () => {
		expect(shortlinks["/goeschel"]).toBe(storefront);

		const response = await worker.fetch(
			new Request("https://jnay.me/goeschel?utm_source=youtube"),
			assets
		);
		expect(response.status).toBe(302);
		expect(response.headers.get("location")).toBe(`${storefront}/?utm_source=youtube`);
	});

	test("the old storefront URLs move permanently, the paper stays", async () => {
		for (const [path, target] of [
			["/goeschel-board", `${storefront}/`],
			["/goeschel-board/", `${storefront}/`],
			["/goeschel-board/thanks", `${storefront}/thanks`],
		]) {
			const response = await worker.fetch(
				new Request(`https://jonaylor.com${path}?utm_source=x`),
				assets
			);
			expect(response.status, path).toBe(301);
			expect(response.headers.get("location")).toBe(`${target}?utm_source=x`);
		}

		const paper = await worker.fetch(
			new Request("https://jonaylor.com/goeschel-board/paper.pdf"),
			assets
		);
		expect(paper.status).toBe(200);
	});
});

test.describe("Interactive Goeschel Board in the post", () => {
	test("shows settled results immediately with reduced motion", async ({ page }) => {
		await page.emulateMedia({ reducedMotion: "reduce" });
		await page.goto(postPath);
		const board = page.locator("goeschel-viewer");
		await board.scrollIntoViewIfNeeded();
		await board.getByText("Flip board").click();
		await expect(board.getByRole("status")).toContainText(`balls in bin ${goeschelBins.at(-1)}`);
		await expect(board.locator("b")).toHaveCount(6);
		await expect(board.getByText("Pause")).toBeHidden();
	});

	test("keeps the compact design without WebGL", async ({ page }) => {
		await page.addInitScript(() => {
			HTMLCanvasElement.prototype.getContext = () => null;
		});
		await page.goto(postPath);
		const poster = page.locator("goeschel-viewer img");
		await poster.scrollIntoViewIfNeeded();
		await expect(poster).toHaveAttribute("src", "/goeschel-board/compact.svg");
		await expect
			.poll(() => poster.evaluate((img: HTMLImageElement) => img.naturalWidth))
			.toBeGreaterThan(0);
	});
});
