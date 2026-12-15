// @ts-check

import sitemap from "@astrojs/sitemap";
import tailwindcss from "@tailwindcss/vite";
import { defineConfig, fontProviders } from "astro/config";

export default defineConfig({
	site: "https://goeschelboard.jonaylor.com",
	output: "static",
	compressHTML: true,

	integrations: [
		sitemap({
			// The post-checkout page and the dev-only previews are noindex.
			filter: (page) => !page.includes("/thanks") && !page.includes("/preview/"),
		}),
	],

	// Same type as jonaylor.com.
	fonts: [
		{
			provider: fontProviders.google(),
			name: "Figtree",
			cssVariable: "--font-figtree",
			weights: [400, 600, 700],
			styles: ["normal"],
			subsets: ["latin"],
			fallbacks: ["system-ui", "sans-serif"],
		},
		{
			provider: fontProviders.google(),
			name: "PT Serif",
			cssVariable: "--font-pt-serif",
			weights: [400, 700],
			styles: ["normal"],
			subsets: ["latin"],
			fallbacks: ["Georgia", "Cambria", "Times New Roman", "Times", "serif"],
		},
		{
			provider: fontProviders.google(),
			name: "JetBrains Mono",
			cssVariable: "--font-jetbrains-mono",
			weights: [400, 500, 600],
			styles: ["normal"],
			subsets: ["latin"],
			fallbacks: ["SFMono-Regular", "Menlo", "Monaco", "Consolas", "Courier New", "monospace"],
		},
	],

	vite: {
		plugins: [tailwindcss()],
	},
});
