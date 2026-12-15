import { expect, type Page, test } from "@playwright/test";
import { goeschelBins, goeschelBoard } from "../src/data/goeschel-board";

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
		await page.goto("/");

		await expect(page).toHaveTitle("Goeschel Board: a Galton board for the 80/20 rule");
		await expect(page.locator("main h1")).toHaveText("Goeschel Board");
		await expect(page.getByText("A Galton board for the 80/20 rule.")).toBeVisible();
		await expect(page.locator('meta[name="robots"]')).toHaveCount(0);
		await expect(page.locator('link[rel="canonical"]')).toHaveAttribute(
			"href",
			"https://goeschelboard.jonaylor.com/"
		);
		await expect(page.locator('meta[property="og:image"]')).toHaveAttribute("content", /^https?:/);

		const ld = await productJsonLd(page);
		expect(ld["@type"]).toBe("Product");
		expect(ld.brand.name).toBe("Goeschel");
		expect(ld.offers.priceCurrency).toBe("USD");

		// The main button follows the config: free files, a link when set, a visible TODO when not.
		if (goeschelBoard.status === "free-download") {
			await expect(page.locator("[data-goeschel-download]").first()).toBeVisible();
			expect(ld.offers.price).toBe("0.00");
		} else if (goeschelBoard.status === "sold-out") {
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

	test("links back to the write-up and the paper on jonaylor.com", async ({ page }) => {
		await page.goto("/");
		await expect(page.locator("[data-goeschel-writeup]")).toHaveAttribute(
			"href",
			"https://jonaylor.com/blog/i-built-a-galton-board-for-the-80-20-rule"
		);
		await expect(
			page.locator('footer a[href="https://jonaylor.com/goeschel-board/paper.pdf"]')
		).toBeVisible();
	});

	test("free download asks for an email, records it with hub and starts the download", async ({
		page,
	}) => {
		const recorded: unknown[] = [];
		await page.route("**/api/downloads", async (route) => {
			recorded.push(route.request().postDataJSON());
			await route.fulfill({ status: 202, json: { status: "recorded" } });
		});
		await page.goto("/preview/free-download");

		await expect(page.locator("[data-buy-button]")).toHaveCount(0);
		await expect(page.locator("[data-goeschel-price]")).toHaveCount(0);
		await expect(page.getByText("Ships to the")).toHaveCount(0);
		expect((await productJsonLd(page)).offers.price).toBe("0.00");

		const forms = page.locator("[data-goeschel-download] form");
		await expect(forms).toHaveCount(2);
		const form = forms.first();
		await expect(form).toHaveAttribute("data-app", "goeschel-board");
		const button = form.getByRole("button", { name: "Download the files" });
		await expect(button).toBeDisabled();

		await form.getByLabel("Email address").fill("reader@example.com");
		await expect(button).toBeEnabled();
		const download = page.waitForEvent("download");
		await button.click();
		expect((await download).suggestedFilename()).toBe("goeschel-board-files.zip");
		expect(recorded).toEqual([{ app: "goeschel-board", email: "reader@example.com", website: "" }]);
	});

	test("serves the zip of cut files and the build guide", async ({ request }) => {
		const zip = await request.get(goeschelBoard.download.href);
		expect(zip.status()).toBe(200);
		const body = await zip.body();
		// Local file header magic, then every file the guide names.
		expect(body.subarray(0, 4).toString("hex")).toBe("504b0304");
		for (const name of [
			"goeschel-board/goeschel-1-front_clear-acrylic.dxf",
			"goeschel-board/goeschel-2-middle_acrylic.dxf",
			"goeschel-board/goeschel-3-back_peg-plate.dxf",
			"goeschel-board/goeschel-4-back-cover.dxf",
			"goeschel-board/peg-fit-test-strip.dxf",
			"goeschel-board/Goeschel-Board-Build-Guide.pdf",
		]) {
			expect(body.includes(Buffer.from(name)), name).toBe(true);
		}
	});

	test("buy buttons open the Payment Link when available", async ({ page }) => {
		await page.goto("/preview/available");
		await expect(page.locator("[data-goeschel-price]")).toHaveText("$49.99");
		await expect(page.locator("[data-goeschel-download]")).toHaveCount(0);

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
		await page.goto("/preview/preorder");

		await expect(page.locator("[data-buy-button]").first()).toHaveAttribute("href", previewLink);
		await expect(page.locator("[data-buy-button]").first()).toContainText("Preorder");
		expect((await productJsonLd(page)).offers.availability).toBe("https://schema.org/PreOrder");
	});

	test("sold out hides the button and shows the next-batch signup", async ({ page }) => {
		await page.goto("/preview/sold-out");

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
		await page.goto("/");

		const overflow = await page.evaluate(
			() => document.documentElement.scrollWidth - document.documentElement.clientWidth
		);
		expect(overflow).toBeLessThanOrEqual(0);
	});

	test("shows the poster only when reduced motion is preferred", async ({ page }) => {
		await page.emulateMedia({ reducedMotion: "reduce" });
		await page.goto("/");

		const clip = page.locator("video[data-gb-autoplay]").last();
		await expect(clip).toHaveAttribute("poster", "/staircase-poster.jpg");
		expect(await clip.evaluate((video: HTMLVideoElement) => video.paused)).toBe(true);
	});

	test("video loads from youtube-nocookie only after a click", async ({ page }) => {
		test.skip(!goeschelBoard.youtubeId, "No video configured");
		await page.route(/youtube(-nocookie)?\.com|ytimg\.com/, (route) => route.abort());
		await page.goto("/");

		const facade = page.locator("[data-yt-facade]");
		await expect(facade.locator("iframe")).toHaveCount(0);
		await facade.getByRole("button", { name: "Play Goeschel Board video" }).click();
		await expect(facade.locator("iframe")).toHaveAttribute(
			"src",
			`https://www.youtube-nocookie.com/embed/${goeschelBoard.youtubeId}?autoplay=1&rel=0`
		);
	});

	test("thanks page is noindex", async ({ page }) => {
		await page.goto("/thanks");

		await expect(page.locator("main h1")).toHaveText("Thanks for your order");
		await expect(page.locator('meta[name="robots"]')).toHaveAttribute("content", "noindex");
	});
});

test.describe("Interactive Goeschel Board", () => {
	const viewer = "goeschel-viewer";

	test("pours, pauses and resumes", async ({ page }) => {
		await page.goto("/");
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

	test("follows a ball from this pour and scrubs both ways", async ({ page }) => {
		await page.emulateMedia({ reducedMotion: "reduce" });
		await page.goto("/");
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
		await page.goto("/");
		const board = page.locator(viewer);
		// The viewer loads when it scrolls into view, which is below the fold on a phone.
		await board.scrollIntoViewIfNeeded();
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
		await page.goto("/");
		const poster = page.locator("goeschel-viewer img");
		await expect(poster).toBeVisible();
		await expect(poster).toHaveAttribute("src", "/compact.svg");
		await expect
			.poll(() => poster.evaluate((img: HTMLImageElement) => img.naturalWidth))
			.toBeGreaterThan(0);
		await expect(page.locator("goeschel-viewer canvas")).toBeHidden();
	});
});
