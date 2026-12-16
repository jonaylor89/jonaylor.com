// Millimetres from the upper left of the compact acrylic board.
export const rows = 4;
export const stages = Array.from({ length: 5 }, (_, i) => ({ x: 29.5 + 30 * i, y: 81.8 + 55 * i }));
export const floor = 367;
export const total = 700;
const spacing = 2.1;
const release = 0.019;
// Shorter rows at the top follow the narrowing space under the hopper lid.
const hopperRows = [82, 82, 82, 82, 81, 78, 72, 63, 52, 26];

type Point = { x: number; y: number; time: number; arc: number; peg: boolean; passed: number };

export function pour() {
	const balls = Array.from({ length: total }, (_, id) => {
		const path: Point[] = [];
		let time = id * release;
		let bin = 0;
		function move(x: number, y: number, duration: number, arc = 0, peg = false) {
			time += duration;
			path.push({ x, y, time, arc, peg, passed: bin });
		}

		move(20, 44.5, 0);
		move(15, 50, 0.06);
		move(13, 59, 0.07);
		move(29.5, 75, 0.15);
		for (const { x, y } of stages) {
			move(x, y - 2.7, 0.065);
			let offset = 0;
			for (let row = 1; row <= rows; row++) {
				offset += Math.random() < 0.5 ? -3 : 3;
				move(x + offset, y + row * 5.2 - 2.7, 0.085, 1.45, true);
			}
			// Four rows leave a central exit. Break that tie fairly in the ideal
			// model and guide survivors past the drawing's offset splitter.
			const survives = offset > 0 || (offset === 0 && Math.random() < 0.5);
			if (!survives) {
				move(x + offset, y + 35, 0.11);
				break;
			}
			const landing = Math.max(7, offset);
			move(x + landing, y + 28.5 + 0.8 * (landing - 5), 0.095);
			bin++;
			move(x + 30, y + 47.4, 0.19);
		}
		return { path, bin, id, time, move, segment: 0 };
	});

	// Pack in arrival order, shuffling each layer so successive pours differ.
	const counts = stages.map(() => 0).concat(0);
	const columns = counts.map(() => Array.from({ length: 12 }, (_, i) => i));
	for (const ball of balls.sort((a, b) => a.time - b.time)) {
		const { bin, path, move } = ball;
		const n = counts[bin]++;
		const row = Math.floor(n / 12);
		const slots = columns[bin];
		const i = n % 12;
		const j = i + Math.floor(Math.random() * (12 - i));
		[slots[i], slots[j]] = [slots[j], slots[i]];
		const x = 29.5 + bin * 30 + (slots[i] - 5.5) * spacing + (row % 2 ? 0.55 : -0.55);
		const y = floor - 1.4 - row * 1.85;
		const last = path[path.length - 1];
		const fall = Math.sqrt((y - last.y) / 1200);
		move(last.x, last.y + (y - last.y) * 0.65, fall * 0.8, (y - last.y) * 0.16);
		move(x, y, fall * 0.2);
		move(x, y, 0.08, 1.7);
	}
	return balls;
}

export function position(ball: ReturnType<typeof pour>[number], elapsed: number) {
	const { path, id } = ball;
	while (ball.segment > 0 && elapsed < path[ball.segment].time) ball.segment--;
	if (elapsed < path[0].time) {
		// Pack the queue along the sloping hopper, below the 8 mm top lip.
		let remaining = id - elapsed / release;
		let row = 0;
		while (row < hopperRows.length - 1 && remaining >= hopperRows[row]) {
			remaining -= hopperRows[row++];
		}
		const dx = remaining * spacing;
		return { x: 20 + dx, y: 44.5 - dx * 0.14 - row * spacing };
	}
	while (ball.segment < path.length - 1 && elapsed >= path[ball.segment + 1].time) ball.segment++;
	const a = path[ball.segment];
	const b = path[ball.segment + 1];
	if (!b) return a;
	const t = (elapsed - a.time) / (b.time - a.time);
	// Deflect sideways on contact, clearing the peg before gravity takes over.
	const sideways = b.peg ? 1 - (1 - t) ** 4 : t;
	return { x: a.x + (b.x - a.x) * sideways, y: a.y + (b.y - a.y) * t - 4 * b.arc * t * (1 - t) };
}
