import { bolts, outline, pegCenters, plateShape } from "../../components/goeschel/plate";

export function GET() {
	const circles = [...bolts, ...pegCenters.map(({ x, y }) => [x, y])]
		.map(([x, y]) => `<circle cx="${x}" cy="${y}" r="1.65"/>`)
		.join("");
	return new Response(
		`<svg xmlns="http://www.w3.org/2000/svg" viewBox="-10 -15 225 405">
 <rect width="205" height="375" fill="#f9f7f1"/>
 <path fill="#cda260" fill-rule="evenodd" d="${outline(plateShape())}"/>
 <g fill="#37383b">${circles}</g>
 </svg>`,
		{ headers: { "Content-Type": "image/svg+xml" } }
	);
}
