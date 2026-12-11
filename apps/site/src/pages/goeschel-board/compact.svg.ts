import { bolts, outline, pegCenters, plateShape } from "../../components/goeschel/plate";

export function GET() {
	const circles = [...bolts, ...pegCenters.map(({ x, y }) => [x, y])]
		.map(([x, y]) => `<circle cx="${x}" cy="${y}" r="1.65"/>`)
		.join("");
	return new Response(
		`<svg xmlns="http://www.w3.org/2000/svg" viewBox="-10 -15 225 405">
 <rect width="205" height="375" fill="#0c0d10"/>
 <path fill="#252d35" stroke="#afc9d4" stroke-width=".65" fill-rule="evenodd" d="${outline(plateShape())}"/>
 <g fill="#b5c2ce">${circles}</g>
 </svg>`,
		{ headers: { "Content-Type": "image/svg+xml" } }
	);
}
