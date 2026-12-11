import * as THREE from "three";
import { floor, rows, stages } from "./pour";

// Traced in millimetres from the compact drawing, with y down from the top edge.
export function plateShape() {
	const face = new THREE.Shape();
	face.moveTo(0, 0).lineTo(205, 0).lineTo(205, 375).lineTo(0, 375).closePath();
	const track = new THREE.Path();
	track
		.moveTo(8, 11)
		.quadraticCurveTo(8, 8, 11, 8)
		.lineTo(194, 8)
		.quadraticCurveTo(197, 8, 197, 11)
		.lineTo(197, 18)
		.quadraticCurveTo(197, 21.5, 193, 22)
		.lineTo(22, 46)
		.bezierCurveTo(19, 46.4, 19, 50, 22, 50.8)
		.lineTo(45, 57.2)
		.quadraticCurveTo(49, 59, 45, 62.5);
	for (const { x, y } of stages) {
		track
			.lineTo(x + 3, y - 8)
			.quadraticCurveTo(x + 1.5, y - 7, x + 2.5, y - 5)
			.lineTo(x + 13.5, y + 14.5)
			.lineTo(x + 40, y + 36);
		if (x === stages[stages.length - 1].x) track.quadraticCurveTo(193, y + 38, 193, y + 41);
		else track.quadraticCurveTo(x + 43.5, y + 38.5, x + 40, y + 41);
	}
	// Return up the dividers, rounding the nose of each splitter.
	track.lineTo(193, floor).lineTo(166, floor);
	for (const { x, y } of [...stages].reverse()) {
		track
			.lineTo(x + 16.5, y + 41)
			.quadraticCurveTo(x + 16.5, y + 40, x + 15.5, y + 39)
			.lineTo(x + 5.8, y + 30.9)
			.bezierCurveTo(x + 4.2, y + 29.6, x + 2.2, y + 32, x + 3.8, y + 33.3)
			.lineTo(x + 12.5, y + 40.5)
			.quadraticCurveTo(x + 13.5, y + 41.2, x + 13.5, y + 42.5)
			.lineTo(x + 13.5, floor)
			.lineTo(x - 13.5, floor)
			.lineTo(x - 13.5, y + 14.5)
			.lineTo(x - 2.5, y - 5)
			.quadraticCurveTo(x - 1.5, y - 7, x - 3, y - 8);
	}
	track.lineTo(12, 61).quadraticCurveTo(8, 58, 8, 54).closePath();
	face.holes.push(track);
	for (const y of [70, 110]) {
		const slot = new THREE.Path();
		slot
			.moveTo(98, y)
			.lineTo(124.5, y)
			.lineTo(127, y + 14)
			.lineTo(136, y + 12.5)
			.lineTo(134, y)
			.lineTo(178, y)
			.lineTo(178, y + 26)
			.lineTo(98, y + 26)
			.closePath();
		face.holes.push(slot);
	}
	const oval = new THREE.Path();
	oval
		.moveTo(148, 178)
		.lineTo(167, 178)
		.absarc(167, 186, 8, -Math.PI / 2, Math.PI / 2, false);
	oval.lineTo(148, 194).absarc(148, 186, 8, Math.PI / 2, 1.5 * Math.PI, false);
	face.holes.push(oval);
	return face;
}

export function plateGeometry(face: THREE.Shape) {
	return new THREE.ExtrudeGeometry(face, {
		depth: 3,
		bevelSegments: 3,
		bevelThickness: 0.24,
		bevelSize: 0.18,
		curveSegments: 10,
	})
		.translate(-102.5, -187.5, -1.5)
		.rotateX(Math.PI);
}

export const bolts = [
	...[4, 201].flatMap((x) => [18, 103, 187.5, 272, 357].map((y) => [x, y])),
	[61.5, 4],
	[102.5, 4],
	[143.5, 4],
	[74, 371],
	[134, 371],
	[74, 77],
	[102, 145],
	[130, 219],
];

// Share the machined profile between the render, contact shadows and SVG fallback.
export function outline(face: THREE.Shape) {
	return [face, ...face.holes]
		.map(
			(path) =>
				`M${path
					.getPoints(8)
					.map((p) => [+p.x.toFixed(2), +p.y.toFixed(2)])
					.join("L")}Z`
		)
		.join("");
}

export const pegCenters = stages.flatMap(({ x, y }) => {
	const centers = [];
	for (let row = 0; row < rows; row++) {
		for (let i = 0; i <= row; i++) centers.push({ x: x + 6 * i - 3 * row, y: y + 5.2 * row });
	}
	return centers;
});
