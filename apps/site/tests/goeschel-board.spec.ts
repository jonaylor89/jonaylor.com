import { expect, type Page, test } from "@playwright/test";
import { goeschelBins, goeschelBoard } from "../src/data/goeschel-board";
import { shortlinks } from "../src/shortlinks";
import worker from "../src/worker";

// Dev-only previews render the same page with a fixed test link and each status.
const previewLink = "https://buy.stripe.com/test_preview";

async function productJsonLd(page: Page) {
	const raw = await page.locator('script[type="application/ld+json"]').first().textContent();
	return JSON.parse(raw ?? "{}");
}

test.beforeEach(async ({ page }) => {
	await page.route("https://plausible.io/**", (route) => route.abort());
});

test.describe("Goeschel Board storefront", () => {
	test("renders the page", async ({ page }) => {
		await page.goto("/goeschel-board");

		await expect(page).toHaveTitle("Goeschel Board: a Galton board for the 80/20 rule");
		await expect(page.locator("main h1")).toHaveText("Goeschel Board");
		await expect(page.getByText("A Galton board for the 80/20 rule.")).toBeVisible();
		await expect(page.locator("[data-goeschel-price]")).toHaveText("$49.99");
		await expect(page.locator('meta[name="robots"]')).toHaveCount(0);
		await expect(page.locator('meta[property="og:image"]')).toHaveAttribute("content", /^https?:/);

		const ld = await productJsonLd(page);
		expect(ld["@type"]).toBe("Product");
		expect(ld.brand.name).toBe("Goeschel");
		expect(ld.offers.price).toBe("49.99");
		expect(ld.offers.priceCurrency).toBe("USD");

		// The main button follows the config: a link when set, a visible TODO when not.
		if (goeschelBoard.status === "sold-out") {
			await expect(page.locator("[data-goeschel-soldout]").first()).toBeVisible();
		} else if (goeschelBoard.paymentLinkUrl) {
			await expect(page.locator("[data-buy-button]").first()).toHaveAttribute(
				"href",
				goeschelBoard.paymentLinkUrl
			);
		} else {
			await expect(page.locator("[data-buy-button-pending]").first()).toContainText("TODO");
		}

		// The YouTube section only appears once a video ID is configured.
		await expect(page.locator("[data-yt-facade]")).toHaveCount(goeschelBoard.youtubeId ? 1 : 0);
	});

	test("buy buttons open the Payment Link when available", async ({ page }) => {
		await page.goto("/goeschel-board/preview/available");

		const buttons = page.locator("[data-buy-button]");
		await expect(buttons).toHaveCount(2);
		for (const button of await buttons.all()) {
			await expect(button).toHaveAttribute("href", previewLink);
			await expect(button).toContainText("$49.99");
		}
		await expect(page.locator("[data-goeschel-soldout]")).toHaveCount(0);
		expect((await productJsonLd(page)).offers.availability).toBe("https://schema.org/InStock");
	});

	test("preorder uses the Payment Link and PreOrder availability", async ({ page }) => {
		await page.goto("/goeschel-board/preview/preorder");

		await expect(page.locator("[data-buy-button]").first()).toHaveAttribute("href", previewLink);
		await expect(page.locator("[data-buy-button]").first()).toContainText("Preorder");
		expect((await productJsonLd(page)).offers.availability).toBe("https://schema.org/PreOrder");
	});

	test("sold out hides the button and shows the next-batch signup", async ({ page }) => {
		await page.goto("/goeschel-board/preview/sold-out");

		await expect(page.locator("[data-buy-button]")).toHaveCount(0);
		await expect(page.locator("[data-buy-button-pending]")).toHaveCount(0);
		const signup = page.locator("[data-goeschel-soldout] [data-newsletter-signup]").first();
		await expect(signup).toBeVisible();
		await expect(signup.locator("h3")).toHaveText("Get notified about the next batch");
		await expect(signup.locator('input[name="email"]')).toBeVisible();
		expect((await productJsonLd(page)).offers.availability).toBe("https://schema.org/SoldOut");
	});

	test("fits a 375px phone without horizontal scroll", async ({ page }) => {
		await page.setViewportSize({ width: 375, height: 812 });
		await page.goto("/goeschel-board");

		const overflow = await page.evaluate(
			() => document.documentElement.scrollWidth - document.documentElement.clientWidth
		);
		expect(overflow).toBeLessThanOrEqual(0);
	});

	test("shows the poster only when reduced motion is preferred", async ({ page }) => {
		await page.emulateMedia({ reducedMotion: "reduce" });
		await page.goto("/goeschel-board");

		const clip = page.locator("video[data-gb-autoplay]").last();
		await expect(clip).toHaveAttribute("poster", "/goeschel-board/staircase-poster.jpg");
		expect(await clip.evaluate((video: HTMLVideoElement) => video.paused)).toBe(true);
	});

	test("is listed on /projects", async ({ page }) => {
		await page.goto("/projects");
		const entry = page.locator('main a[href="https://jonaylor.com/goeschel-board"]');
		await expect(entry).toHaveText("Goeschel Board");
	});

	test("thanks page is noindex", async ({ page }) => {
		await page.goto("/goeschel-board/thanks");

		await expect(page.locator("main h1")).toHaveText("Thanks for your order");
		await expect(page.locator('meta[name="robots"]')).toHaveAttribute("content", "noindex");
	});
});

test.describe("Goeschel Board blog post", () => {
	const postPath = "/blog/i-built-a-galton-board-for-the-80-20-rule";

	test("post and storefront link to each other, never to a missing page", async ({ page }) => {
		const post = await page.goto(postPath);
		const published = post?.status() === 200;

		await page.goto("/goeschel-board");
		const writeup = page.locator("[data-goeschel-writeup]");
		if (!published) {
			// Draft posts aren't built, so the storefront must not link to one.
			await expect(writeup).toHaveCount(0);
			return;
		}
		await expect(writeup).toHaveAttribute("href", postPath);

		await page.goto(postPath);
		await expect(page.locator('a[href="/goeschel-board"]').first()).toBeVisible();
		await expect(page.locator('a[href="/goeschel-board/paper.pdf"]').first()).toBeVisible();
		const pdf = await page.request.get("/goeschel-board/paper.pdf");
		expect(pdf.status()).toBe(200);
		expect(pdf.headers()["content-type"]).toContain("application/pdf");
	});
});

test.describe("Goeschel short link", () => {
	test("jnay.me/goeschel redirects to the storefront", async () => {
		expect(shortlinks["/goeschel"]).toBe("https://jonaylor.com/goeschel-board");

		const response = await worker.fetch(
			new Request("https://jnay.me/goeschel?utm_source=youtube"),
			{
				ASSETS: { fetch: async () => new Response("not used", { status: 500 }) },
			}
		);
		expect(response.status).toBe(302);
		expect(response.headers.get("location")).toBe(
			"https://jonaylor.com/goeschel-board?utm_source=youtube"
		);
	});
});

test.describe("Interactive Goeschel Board", () => {
	const viewer = "goeschel-viewer";

	test("pours, pauses and resumes on the storefront", async ({ page }) => {
		await page.goto("/goeschel-board");
		const board = page.locator(viewer);
		const counts = () =>
			board
				.locator("b")
				.evaluateAll((bins) => bins.reduce((sum, bin) => sum + Number(bin.textContent), 0));
		await expect.poll(counts).toBe(700);
		await board.getByRole("button", { name: "Flip board" }).click();
		await expect.poll(counts).toBe(0);
		await expect.poll(counts).toBeGreaterThan(0);
		await board.getByText("Pause").click();
		const paused = await counts();
		await board.locator("canvas").press("ArrowRight");
		await board.locator("canvas").press("Home");
		expect(await counts()).toBe(paused);
		await board.getByText("Resume").click();
		await expect.poll(counts).toBeGreaterThan(paused);
	});

	test("shows settled results immediately with reduced motion on the post", async ({ page }) => {
		await page.emulateMedia({ reducedMotion: "reduce" });
		const response = await page.goto("/blog/i-built-a-galton-board-for-the-80-20-rule");
		test.skip(response?.status() === 404, "Draft post");
		const board = page.locator(viewer);
		await board.scrollIntoViewIfNeeded();
		await board.getByText("Flip board").click();
		await expect(board.getByRole("status")).toContainText("balls in bin ≥19.8");
		await expect(board.locator("b")).toHaveCount(6);
		await expect(board.getByText("Pause")).toBeHidden();
	});

	test("follows a ball from this pour and scrubs both ways", async ({ page }) => {
		await page.emulateMedia({ reducedMotion: "reduce" });
		await page.goto("/goeschel-board");
		const board = page.locator(viewer);
		const bins = board.locator("b");
		await expect(board.getByRole("status")).toContainText("balls in bin");
		const before = await bins.allTextContents();
		await board.getByText("Follow a ball").click();
		const timeline = board.getByRole("slider");
		await expect(board.getByText("Stage 1 / 5")).toBeVisible();
		await timeline.press("End");
		const last = before.findLastIndex((value) => Number(value) > 0);
		await expect(board.locator("[data-step]")).toHaveText(`Bin ${goeschelBins[last]}`);
		await expect(board.locator("[data-odds]")).toContainText(`1/${2 ** last}`);
		await timeline.press("Home");
		await expect(board.getByText("Stage 1 / 5")).toBeVisible();
		await board.getByText("Resume").click();
		await expect.poll(async () => Number(await timeline.inputValue())).toBeGreaterThan(0);
		await board.getByText("Full board").click();
		await expect(bins).toHaveText(before);
	});

	test("separates the four sheets and reassembles the same pour", async ({ page }) => {
		await page.setViewportSize({ width: 375, height: 812 });
		await page.emulateMedia({ reducedMotion: "reduce" });
		await page.goto("/goeschel-board");
		const board = page.locator(viewer);
		await expect(board.getByRole("status")).toContainText("balls in bin");
		const counts = await board.locator("b").allTextContents();
		await board.getByRole("button", { name: "See layers" }).click();
		const legend = board.getByRole("list", { name: "Acrylic layers from front to back" });
		await expect(legend.getByRole("listitem")).toHaveText([
			"1Front coverClear acrylic",
			"2Ball pathClear acrylic",
			"3Peg holesBlack acrylic",
			"4Back panelBlack acrylic",
		]);
		await expect(board.getByText("Flip board")).toBeHidden();
		await board.locator("canvas").press("ArrowLeft");
		await board.getByRole("button", { name: "Assemble" }).click();
		await expect(legend).toBeHidden();
		await expect(board.locator("b")).toHaveText(counts);
		await expect(board.getByText("Flip board")).toBeVisible();
	});

	test("keeps the compact design without WebGL", async ({ page }) => {
		await page.addInitScript(() => {
			HTMLCanvasElement.prototype.getContext = () => null;
		});
		await page.goto("/goeschel-board");
		const poster = page.locator("goeschel-viewer img");
		await expect(poster).toBeVisible();
		await expect(poster).toHaveAttribute("src", "/goeschel-board/compact.svg");
		await expect
			.poll(() => poster.evaluate((img: HTMLImageElement) => img.naturalWidth))
			.toBeGreaterThan(0);
		await expect(page.locator("goeschel-viewer canvas")).toBeHidden();
	});
});
