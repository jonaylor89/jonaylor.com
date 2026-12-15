import { goeschelBins } from "@jonaylor/goeschel/bins";
import { expect, test } from "@playwright/test";
import { shortlinks } from "../src/shortlinks";
import worker from "../src/worker";

const postPath = "/blog/i-built-a-galton-board-for-the-80-20-rule";
const postUrl = `https://jonaylor.com${postPath}`;
const zipPath = "/goeschel-board/goeschel-board-files.zip";
const youtubeId = "NZP_k-Q90Nw";
const assets = { ASSETS: { fetch: async () => new Response("asset", { status: 200 }) } };

test.beforeEach(async ({ page }) => {
	await page.route("https://plausible.io/**", (route) => route.abort());
});

test.describe("Goeschel Board blog post", () => {
	test("has the download box, the paper link and the video", async ({ page }) => {
		await page.goto(postPath);
		await expect(page.locator("#goeschel-download")).toBeVisible();
		await expect(page.locator('a[href="/goeschel-board/paper.pdf"]').first()).toBeVisible();
		await expect(page.locator("main iframe").first()).toHaveAttribute(
			"src",
			`https://www.youtube.com/embed/${youtubeId}`
		);

		const pdf = await page.request.get("/goeschel-board/paper.pdf");
		expect(pdf.status()).toBe(200);
		expect(pdf.headers()["content-type"]).toContain("application/pdf");
	});

	test("download asks for an email, records it with hub and starts the download", async ({
		page,
	}) => {
		const recorded: unknown[] = [];
		await page.route("**/api/downloads", async (route) => {
			recorded.push(route.request().postDataJSON());
			await route.fulfill({ status: 202, json: { status: "recorded" } });
		});
		await page.goto(postPath);

		const form = page.locator("#goeschel-download form");
		await expect(form).toHaveAttribute("data-app", "goeschel-board");
		const button = form.getByRole("button", { name: "Download", exact: true });
		await expect(button).toBeDisabled();

		await form.getByLabel("Email address").fill("reader@example.com");
		await expect(button).toBeEnabled();
		const download = page.waitForEvent("download");
		await button.click();
		expect((await download).suggestedFilename()).toBe("goeschel-board-files.zip");
		expect(recorded).toEqual([{ app: "goeschel-board", email: "reader@example.com", website: "" }]);
	});

	test("serves the zip of cut files and the build guide", async ({ request }) => {
		const zip = await request.get(zipPath);
		expect(zip.status()).toBe(200);
		const body = await zip.body();
		// Local file header magic, then every file the guide names.
		expect(body.subarray(0, 4).toString("hex")).toBe("504b0304");
		for (const name of [
			"goeschel-board/galton-1-front_clear-acrylic.dxf",
			"goeschel-board/galton-2-middle_acrylic.dxf",
			"goeschel-board/galton-3-back_peg-plate.dxf",
			"goeschel-board/galton-4-back-cover.dxf",
			"goeschel-board/peg-fit-test-strip.dxf",
			"goeschel-board/Goeschel-Board-Build-Guide.pdf",
		]) {
			expect(body.includes(Buffer.from(name)), name).toBe(true);
		}
	});

	test("download box fits a 375px phone", async ({ page }) => {
		await page.setViewportSize({ width: 375, height: 812 });
		await page.goto(postPath);
		await page.locator("#goeschel-download").scrollIntoViewIfNeeded();
		const overflow = await page.evaluate(
			() => document.documentElement.scrollWidth - document.documentElement.clientWidth
		);
		expect(overflow).toBeLessThanOrEqual(0);
	});

	test("is listed on /projects", async ({ page }) => {
		await page.goto("/projects");
		await expect(page.locator(`main a[href="${postUrl}"]`)).toHaveText("Goeschel Board");
	});
});

test.describe("Goeschel redirects", () => {
	test("jnay.me/goeschel goes to the post", async () => {
		expect(shortlinks["/goeschel"]).toBe(postUrl);

		const response = await worker.fetch(
			new Request("https://jnay.me/goeschel?utm_source=youtube"),
			assets
		);
		expect(response.status).toBe(302);
		expect(response.headers.get("location")).toBe(`${postUrl}?utm_source=youtube`);
	});

	test("the old storefront URLs move to the post, the files stay", async () => {
		for (const path of ["/goeschel-board", "/goeschel-board/", "/goeschel-board/thanks"]) {
			const response = await worker.fetch(
				new Request(`https://jonaylor.com${path}?utm_source=x`),
				assets
			);
			expect(response.status, path).toBe(301);
			expect(response.headers.get("location")).toBe(`${postUrl}?utm_source=x`);
		}

		for (const path of ["/goeschel-board/paper.pdf", zipPath]) {
			const response = await worker.fetch(new Request(`https://jonaylor.com${path}`), assets);
			expect(response.status, path).toBe(200);
		}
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

	test("follows a ball and scrubs to its bin", async ({ page }) => {
		await page.emulateMedia({ reducedMotion: "reduce" });
		await page.goto(postPath);
		const board = page.locator("goeschel-viewer");
		await board.scrollIntoViewIfNeeded();
		const bins = board.locator("b");
		await expect(board.getByRole("status")).toContainText("balls in bin");
		const before = await bins.allTextContents();
		await board.getByText("Follow a ball").click();
		const timeline = board.getByRole("slider");
		await expect(board.getByText("Stage 1 / 5")).toBeVisible();
		await timeline.press("End");
		await expect(board.locator("[data-step]")).toHaveText(/^Bin /);
		await board.getByText("Full board").click();
		await expect(bins).toHaveText(before);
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
