import { compactSvg } from "@jonaylor/goeschel/compact-svg";

// The blog post's viewer shows this drawing when WebGL isn't available.
export function GET() {
	return new Response(compactSvg(), { headers: { "Content-Type": "image/svg+xml" } });
}
