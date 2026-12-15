import { compactSvg } from "@jonaylor/goeschel/compact-svg";

// The viewer shows this drawing when WebGL isn't available.
export function GET() {
	return new Response(compactSvg(), { headers: { "Content-Type": "image/svg+xml" } });
}
