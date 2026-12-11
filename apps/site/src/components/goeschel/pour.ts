// Millimetres from the upper left of the acrylic face. The five peg rows
// and median split follow S5Board in animations/pareto-galton.
export const stages = Array.from({ length: 6 }, (_, i) => ({
	x: 24 + 26 * i,
	y: 58 + 46 * i,
}));
export const floor = 345;
export const total = 700;
export const spacing = 2.4;
export const release = 0.019;

type Point = { x: number; y: number; time: number; arc: number; peg: boolean };

export function pour() {
	const balls = Array.from({ length: total }, (_, id) => {
		const path: Point[] = [];
		let time = id * release;
		function move(x: number, y: number, duration: number, arc = 0, peg = false) {
			time += duration;
			path.push({ x, y, time, arc, peg });
		}

		move(24, 38, 0);
		let bin = 0;
		for (const { x, y } of stages) {
			move(x, y - 2, 0.1, 2);
			let offset = 0;
			for (let row = 1; row <= 5; row++) {
				offset += Math.random() < 0.5 ? -2 : 2;
				move(x + offset, y + row * 5 - 2, 0.075, 2, true);
			}
			if (offset < 0) break;

			// Roll along the ramp, then into the next funnel.
			move(x + offset, y + 25 + offset * 0.4, 0.04);
			move(x + 26, y + 35.4, 0.16);
			bin++;
		}
		return { path, bin, id, time, move, segment: 0 };
	});

	// Pack in arrival order, shuffling each layer so successive pours differ.
	const counts = stages.map(() => 0).concat(0);
	const columns = counts.map(() => Array.from({ length: 10 }, (_, i) => i));
	for (const ball of balls.sort((a, b) => a.time - b.time)) {
		const { bin, path, move } = ball;
		const n = counts[bin]++;
		const row = Math.floor(n / 10);
		const slots = columns[bin];
		const i = n % 10;
		const j = i + Math.floor(Math.random() * (10 - i));
		[slots[i], slots[j]] = [slots[j], slots[i]];
		const x = 24 + bin * 26 + (slots[i] - 4.5) * spacing + (row % 2 ? 0.55 : -0.55);
		const y = floor - 2 - row * 2.1;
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
		// Ten layers drain into the throat from the sloping reservoir.
		const remaining = id - elapsed / release;
		const dx = (remaining % 70) * spacing;
		return { x: 24 + dx, y: 38 - dx * 0.05 - Math.floor(remaining / 70) * spacing };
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
