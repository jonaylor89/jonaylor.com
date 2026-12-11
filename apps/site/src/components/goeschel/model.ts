import * as THREE from "three";
import { RoundedBoxGeometry } from "three/addons/geometries/RoundedBoxGeometry.js";
import { goeschelBins } from "../../data/goeschel-board";
import { floor, position, pour, stages, total } from "./pour";
import { cover, dial, glow, studio } from "./studio";

export function model(canvas: HTMLCanvasElement) {
	const context = canvas.getContext("webgl2", { alpha: true, antialias: true });
	if (!context) return;
	const renderer = new THREE.WebGLRenderer({ canvas, context, alpha: true });
	const scene = new THREE.Scene();
	const camera = new THREE.PerspectiveCamera(25, 1, 1, 2000);
	camera.position.z = 935;
	const board = new THREE.Group();
	scene.add(board, new THREE.HemisphereLight(0xe0f5ff, 0x627490, 1.4));
	function light(x: number, y: number, color: number) {
		const lamp = new THREE.DirectionalLight(color, 2.3);
		lamp.position.set(x, y, 4);
		scene.add(lamp);
	}
	light(-4, 6, 0xffffff);
	light(5, -2, 0xb6ddff);

	const envMap = studio();
	const steel = new THREE.MeshPhongMaterial({
		color: 0x8891a1,
		envMap,
		combine: THREE.MixOperation,
		reflectivity: 0.84,
		specular: 0xffffff,
		shininess: 54,
	});
	const edge = new THREE.MeshPhongMaterial({
		color: 0x524d45,
		envMap,
		combine: THREE.MixOperation,
		reflectivity: 0.52,
		specular: 0xece7dc,
		shininess: 40,
	});
	const brass = new THREE.MeshPhongMaterial({
		color: 0xf0b352,
		envMap,
		reflectivity: 0.8,
		specular: 0xffffff,
		shininess: 36,
	});
	const glass = cover();
	function part(
		geometry: THREE.BufferGeometry,
		material: THREE.Material,
		x: number,
		y: number,
		z: number
	) {
		const mesh = new THREE.Mesh(geometry, material);
		mesh.position.set(x - 102.5, 187.5 - y, z);
		board.add(mesh);
		return mesh;
	}
	const plate = new RoundedBoxGeometry(205, 375, 3, 3, 1.5);
	const rim = new THREE.EdgesGeometry(plate, 14);
	for (const z of [-5, -2, 1, 4]) {
		part(plate, z === -5 ? edge : glass, 102.5, 187.5, z);
		const lines = new THREE.LineSegments(
			rim,
			new THREE.LineBasicMaterial({
				color: 0xa6e1ef,
				transparent: true,
				opacity: 0.14,
			})
		);
		lines.position.z = z;
		board.add(lines);
	}

	part(
		new THREE.PlaneGeometry(201, 371),
		new THREE.MeshBasicMaterial({ map: dial() }),
		102.5,
		187.5,
		-3.4
	);

	const cylinder = new THREE.CylinderGeometry(1, 1, 1, 24).rotateX(Math.PI / 2);
	for (const x of [6, 199]) {
		for (const y of [6, 187.5, 369]) {
			part(cylinder, brass, x, y, 6).scale.set(3.3, 3.3, 1);
			part(cylinder, steel, x, y, 7).scale.set(2.3, 2.3, 1.4);
			part(new THREE.BoxGeometry(3, 0.6, 0.5), edge, x, y, 7.7).rotation.z = x + y;
		}
	}
	const rail = new RoundedBoxGeometry(1, 1.2, 6, 1, 0.12);
	const inlay = new THREE.BoxGeometry(1, 0.32, 0.2);
	function wall(x: number, y: number, u: number, v: number) {
		const bar = part(rail, edge, (x + u) / 2, (y + v) / 2, 0);
		bar.scale.x = Math.hypot(u - x, v - y);
		bar.rotation.z = Math.atan2(y - v, u - x);
		const stripe = part(inlay, brass, (x + u) / 2, (y + v) / 2, 3.1);
		stripe.scale.x = bar.scale.x;
		stripe.rotation.z = bar.rotation.z;
	}
	wall(11, floor, 193, floor);
	wall(11, 29, 11, floor);
	wall(193, 14, 193, floor);
	wall(11, 29, 22, 40);
	wall(26, 40, 193, 31.65);
	const red = new THREE.MeshPhongMaterial({ color: 0xf73420, emissive: 0x8c1403, shininess: 20 });
	const knife = new THREE.ConeGeometry(2, 5, 12);
	const pegs = new THREE.InstancedMesh(
		new THREE.LatheGeometry(
			[
				new THREE.Vector2(0, -0.5),
				new THREE.Vector2(1, -0.5),
				new THREE.Vector2(1, 0.44),
				new THREE.Vector2(0.84, 0.5),
				new THREE.Vector2(0, 0.5),
			],
			20
		).rotateX(Math.PI / 2),
		brass,
		90
	);
	board.add(pegs);
	let peg = 0;
	for (const { x, y } of stages) {
		for (let row = 0; row < 5; row++) {
			for (let i = 0; i <= row; i++) {
				pegs.setMatrixAt(
					peg++,
					new THREE.Matrix4()
						.makeScale(0.76, 0.76, 6)
						.setPosition(x + 4 * i - 2 * row - 102.5, 187.5 - y - 5 * row, 0)
				);
			}
		}
		part(knife, red, x, y + 28, 0);
		wall(x, y + 27, x + 24, y + 36.6);
		wall(x + 28, y + 36.6, x + 39, y + 30);
		wall(x + 13, y + 32.2, x + 13, floor);
	}

	const beads = new THREE.InstancedMesh(new THREE.SphereGeometry(1.16, 12, 8), steel, total);
	beads.frustumCulled = false;
	board.add(beads);
	// Replay a real trajectory from this pour. Prefer a ball in the last bin.
	const gold = part(
		new THREE.SphereGeometry(1.18, 32, 24),
		new THREE.MeshPhongMaterial({
			color: 0xffb411,
			emissive: 0xc15700,
			shininess: 18,
			specular: 0xffffff,
		}),
		0,
		0,
		0
	);
	gold.add(glow());
	const trail = new THREE.InstancedMesh(
		new THREE.SphereGeometry(1, 8, 6),
		new THREE.MeshBasicMaterial({ color: 0xffc342 }),
		48
	);
	trail.frustumCulled = false;
	board.add(trail);
	const pivot = new THREE.Vector3();
	const matrix = new THREE.Matrix4();
	let balls = pour();
	let hero = balls[balls.length - 1];
	let zoom = 1;
	const counts = goeschelBins.map(() => 0);
	return {
		reset() {
			balls = pour();
		},
		select() {
			const furthest = Math.max(...balls.map((b) => b.bin));
			const candidates = balls.filter((b) => b.bin === furthest);
			hero = candidates[Math.floor(Math.random() * candidates.length)];
			return { bin: hero.bin, duration: hero.path[hero.path.length - 1].time - hero.path[0].time };
		},
		follow(t: number, blend: number) {
			const elapsed = hero.path[0].time + t;
			const { x, y } = position(hero, elapsed);
			beads.visible = false;
			gold.visible = trail.visible = true;
			gold.position.set(x - 102.5, 187.5 - y, 0);
			const sample = { ...hero };
			for (let i = 0; i < trail.count; i++) {
				const p = position(sample, Math.max(hero.path[0].time, elapsed - i * 0.006));
				const r = 0.3 * (1 - i / trail.count);
				trail.setMatrixAt(i, matrix.makeScale(r, r, r).setPosition(p.x - 102.5, 187.5 - p.y, 0));
			}
			trail.instanceMatrix.needsUpdate = true;
			// Low-pass the camera target so it follows the staircase, not each bounce.
			pivot.set(0, 0, 0);
			for (let i = -10; i <= 10; i++) {
				const p = position(sample, Math.max(hero.path[0].time, elapsed + i * 0.026));
				pivot.x += p.x - 102.5;
				pivot.y += 187.5 - p.y;
			}
			pivot.multiplyScalar(blend / 21);
			zoom = 1 / (1 - blend * 0.86);
			return Math.min(hero.bin, Math.floor(hero.segment / 8));
		},
		update(time: number) {
			zoom = 1;
			pivot.set(0, 0, 0);
			gold.visible = trail.visible = false;
			beads.visible = true;
			counts.fill(0);
			for (const ball of balls) {
				const { x, y } = position(ball, time);
				beads.setMatrixAt(ball.id, matrix.makeTranslation(x - 102.5, 187.5 - y, 0));
				if (ball.segment === ball.path.length - 1) counts[ball.bin]++;
			}
			beads.instanceMatrix.needsUpdate = true;
			return counts;
		},
		draw(yaw: number, pitch: number) {
			const { clientWidth: w, clientHeight: h } = canvas;
			if (!w || !h) return;
			const ratio = Math.min(devicePixelRatio, 2);
			if (canvas.width !== Math.round(w * ratio) || canvas.height !== Math.round(h * ratio)) {
				renderer.setSize(Math.round(w * ratio), Math.round(h * ratio), false);
				camera.aspect = w / h;
				camera.updateProjectionMatrix();
			}
			board.rotation.set(pitch, yaw, 0, "YXZ");
			board.position.copy(pivot).applyQuaternion(board.quaternion).negate();
			camera.position.z = 935 / zoom;
			renderer.render(scene, camera);
		},
	};
}
