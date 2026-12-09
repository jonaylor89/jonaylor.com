// Single source of truth for the Goeschel Board storefront (/goeschel-board).
// Edit this file to open, change, or close a batch. Nothing here is secret:
// checkout is a hosted Stripe Payment Link, so the site holds no Stripe keys.

export type GoeschelStatus = "preorder" | "available" | "sold-out";

export const goeschelBoard = {
	/** "preorder" | "available" open the Payment Link; "sold-out" shows the waitlist signup. */
	status: "available" as GoeschelStatus,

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
	youtubeId: null as string | null,

	contactEmail: "goeschel@jnay.me",

	specs: {
		size: "205 mm × 375 mm (8.1 in × 14.8 in)",
		/** TODO: measure with calipers (4 acrylic layers plus bolt heads and nuts). */
		depth: null as string | null,
		/** TODO: weigh the board. */
		weight: null as string | null,
		/** TODO: weigh the packed box (for the shipping quote; not shown on the page). */
		packedWeight: null as string | null,
		balls: "About 700 steel balls, 2 mm",
		materials: "Clear acrylic, black acrylic, M2 nuts, bolts and washers",
	},
} as const;

/** Bin labels: each bin is ×1.82 the previous one. */
export const goeschelBins = ["1", "1.82", "3.30", "6.01", "10.9", "19.8", "≥36"] as const;

/** Expected share of balls per bin: ½, ¼, ⅛ … and the last bin keeps the remainder. */
export const goeschelShares = ["½", "¼", "⅛", "1/16", "1/32", "1/64", "1/64"] as const;

export const schemaAvailability: Record<GoeschelStatus, string> = {
	available: "https://schema.org/InStock",
	preorder: "https://schema.org/PreOrder",
	"sold-out": "https://schema.org/SoldOut",
};

export function formatUsd(amount: number): string {
	return `$${amount.toFixed(2)}`;
}
