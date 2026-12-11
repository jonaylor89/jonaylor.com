import * as THREE from "three";
import { RoundedBoxGeometry } from "three/addons/geometries/RoundedBoxGeometry.js";
import { goeschelBins } from "../../data/goeschel-board";
import { bolts, outline, pegCenters, plateGeometry, plateShape } from "./plate";
import { position, pour, total } from "./pour";
import { cover, glow, recesses, studio } from "./studio";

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
	const insert = new THREE.MeshPhongMaterial({
		color: 0xd59f56,
		specular: 0x5a4932,
		shininess: 45,
	});
	const pegMaterial = new THREE.MeshPhongMaterial({
		color: 0x25272b,
		specular: 0x80848a,
		shininess: 32,
	});
	const face = plateShape();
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
	const plate = new RoundedBoxGeometry(205, 375, 2, 3, 0.8);
	const rim = new THREE.EdgesGeometry(plate, 14);
	for (const z of [-5, -3, 3]) {
		part(plate, z === 3 ? glass : edge, 102.5, 187.5, z);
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
		new THREE.PlaneGeometry(205, 375),
		new THREE.MeshBasicMaterial({ map: recesses(outline(face), pegCenters) }),
		102.5,
		187.5,
		-1.8
	);
	part(plateGeometry(face), insert, 102.5, 187.5, 0);
	const cylinder = new THREE.CylinderGeometry(1, 1, 1, 24).rotateX(Math.PI / 2);
	const groove = new THREE.BoxGeometry(2.6, 0.5, 0.25);
	for (const [x, y] of bolts) {
		part(cylinder, edge, x, y, 4.25).scale.set(2.45, 2.45, 0.5);
		part(cylinder, steel, x, y, 5).scale.set(1.8, 1.8, 1.1);
		part(groove, pegMaterial, x, y, 5.5).rotation.z = x + y;
		part(cylinder, steel, x, y, -6.5).scale.set(2, 2, 1);
	}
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
		pegMaterial,
		pegCenters.length
	);
	board.add(pegs);
	pegCenters.forEach(({ x, y }, index) => {
		pegs.setMatrixAt(
			index,
			new THREE.Matrix4().makeScale(1.65, 1.65, 3.7).setPosition(x - 102.5, 187.5 - y, 0)
		);
	});

	const beads = new THREE.InstancedMesh(new THREE.SphereGeometry(1, 12, 8), steel, total);
	beads.frustumCulled = false;
	board.add(beads);
	// Replay a real trajectory from this pour. Prefer a ball in the last bin.
	const gold = part(
		new THREE.SphereGeometry(1, 32, 24),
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
			return hero.path[hero.segment].passed;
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
