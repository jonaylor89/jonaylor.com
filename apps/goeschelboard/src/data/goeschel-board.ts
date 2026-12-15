// Single source of truth for the Goeschel Board storefront (/goeschel-board).
// Edit this file to open, change, or close a batch. Nothing here is secret:
// checkout is a hosted Stripe Payment Link, so the site holds no Stripe keys.

export type GoeschelStatus = "free-download" | "preorder" | "available" | "sold-out";

export const goeschelBoard = {
	/**
	 * "free-download" gives away the laser-cut files for an email (no checkout).
	 * "preorder" | "available" open the Payment Link; "sold-out" shows the waitlist signup.
	 */
	status: "free-download" as GoeschelStatus,

	/** The free build files. `app` must match the slug in hub's DOWNLOADABLE_APPS. */
	download: {
		app: "goeschel-board",
		href: "/goeschel-board-files.zip",
		/** Set to true once the instructions PDF is inside the zip. */
		includesInstructions: true,
	},

	/** TODO: paste the live Stripe Payment Link (https://buy.stripe.com/...). Empty = button shows "coming soon". */
	paymentLinkUrl: "",

	priceUsd: 49.99,
	batchSize: 10,
	/** Ships within this many days of ordering. */
	shipsWithinDays: 7,
	maxPerOrder: 2,
	shipsTo: "United States only for now",
	/** TODO: flat shipping cost in USD, from a real Pirate Ship quote for the packed box. */
	shippingUsd: null as number | null,
	returnsWithinDays: 30,

	/** YouTube video ID (the part after watch?v=). null hides the video section. */
	youtubeId: "NZP_k-Q90Nw" as string | null,

	contactEmail: "goeschel@jnay.me",

	specs: {
		size: "205 mm × 375 mm (8.1 in × 14.8 in)",
		/** TODO: measure with calipers (4 acrylic layers plus bolt heads and nuts). */
		depth: null as string | null,
		/** TODO: weigh the board. */
		weight: null as string | null,
		/** TODO: weigh the packed box (for the shipping quote; not shown on the page). */
		packedWeight: null as string | null,
		balls: "About 850 steel balls, 2 mm",
		materials: "Clear acrylic, black acrylic, M3 nuts, bolts and washers",
	},
} as const;

export { goeschelBins, goeschelShares } from "@jonaylor/goeschel/bins";

export const schemaAvailability: Record<GoeschelStatus, string> = {
	"free-download": "https://schema.org/InStock",
	available: "https://schema.org/InStock",
	preorder: "https://schema.org/PreOrder",
	"sold-out": "https://schema.org/SoldOut",
};

export function formatUsd(amount: number): string {
	return `$${amount.toFixed(2)}`;
}
