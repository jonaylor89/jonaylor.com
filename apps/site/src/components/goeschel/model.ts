import * as THREE from "three";
import { RoundedBoxGeometry } from "three/addons/geometries/RoundedBoxGeometry.js";
import { goeschelBins } from "../../data/goeschel-board";
import { bolts, pegCenters, pegSheet, plateGeometry, plateShape } from "./plate";
import { floor, position, pour, total } from "./pour";
import { clearAcrylic, glow, landingLight, studio } from "./studio";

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
		color: 0x455d74,
		envMap,
		combine: THREE.MixOperation,
		reflectivity: 0.52,
		specular: 0xe1f6ff,
		shininess: 40,
	});
	const black = new THREE.MeshPhongMaterial({ color: 0x0e0e11, specular: 0x32373e, shininess: 55 });
	const pegMaterial = new THREE.MeshPhongMaterial({ color: 0x7eacc6, specular: 0xe9fbff });
	const hardware = new THREE.Group();
	board.add(hardware);
	function part(
		geometry: THREE.BufferGeometry,
		material: THREE.Material,
		x: number,
		y: number,
		z: number
	) {
		const mesh = new THREE.Mesh(geometry, material);
		mesh.position.set(x - 102.5, 187.5 - y, z);
		hardware.add(mesh);
		return mesh;
	}
	// Sheet thicknesses are illustrative. The cutout is centered on the ball plane.
	const plain = new RoundedBoxGeometry(205, 375, 2, 2, 0.45);
	const softbox = new THREE.Vector2();
	const sheets = [
		part(plain, black, 102.5, 187.5, -4.5),
		part(plateGeometry(pegSheet(), 2), black, 102.5, 187.5, -2.5),
		part(plateGeometry(plateShape(), 3), clearAcrylic(0.1, softbox), 102.5, 187.5, 0),
		part(plain, clearAcrylic(0.018, softbox), 102.5, 187.5, 2.5),
	];
	board.add(...sheets);
	const depths = sheets.map((sheet) => sheet.position.z);
	sheets.forEach((sheet, i) => {
		const lines = new THREE.LineSegments(
			new THREE.EdgesGeometry(sheet.geometry, 16),
			new THREE.LineBasicMaterial({
				color: i < 2 ? 0x78b6d6 : 0x8ce3ff,
				transparent: true,
				opacity: i < 2 ? 0.44 : 0.43,
			})
		);
		sheet.add(lines);
	});
	const cylinder = new THREE.CylinderGeometry(1, 1, 1, 24).rotateX(Math.PI / 2);
	const groove = new THREE.BoxGeometry(2.6, 0.5, 0.25);
	for (const [x, y] of bolts) {
		part(cylinder, edge, x, y, 3.75).scale.set(2.45, 2.45, 0.5);
		part(cylinder, steel, x, y, 4.5).scale.set(1.8, 1.8, 1.1);
		part(groove, pegMaterial, x, y, 5).rotation.z = x + y;
		part(cylinder, steel, x, y, -6).scale.set(2, 2, 1);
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
	hardware.add(pegs);
	pegCenters.forEach(({ x, y }, index) => {
		pegs.setMatrixAt(
			index,
			new THREE.Matrix4().makeScale(1.65, 1.65, 4.9).setPosition(x - 102.5, 187.5 - y, -1)
		);
	});

	const beads = new THREE.InstancedMesh(new THREE.SphereGeometry(1, 12, 8), steel, total);
	beads.frustumCulled = false;
	hardware.add(beads);
	const pool = landingLight();
	const lights = goeschelBins.map((_, i) => {
		const material = new THREE.MeshBasicMaterial({
			map: pool,
			blending: THREE.AdditiveBlending,
			transparent: true,
			depthWrite: false,
		});
		const mesh = part(new THREE.PlaneGeometry(28, 23), material, 29.5 + 30 * i, floor, 1.1);
		return { mesh, material };
	});
	const landed = goeschelBins.map(() => -Infinity);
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
	hardware.add(trail);
	const pivot = new THREE.Vector3();
	const matrix = new THREE.Matrix4();
	let balls = pour();
	let hero = balls[balls.length - 1];
	let zoom = 1;
	const counts = goeschelBins.map(() => 0);
	return {
		isFading(time: number) {
			return time - Math.max(...landed) < 0.36;
		},
		lightAt(x: number, y: number) {
			softbox.set(x * 0.16, y * 0.09);
		},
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
			for (const { mesh } of lights) mesh.visible = false;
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
			landed.fill(-Infinity);
			for (const ball of balls) {
				const { x, y } = position(ball, time);
				beads.setMatrixAt(ball.id, matrix.makeTranslation(x - 102.5, 187.5 - y, 0));
				if (ball.segment === ball.path.length - 1) {
					counts[ball.bin]++;
					landed[ball.bin] = Math.max(landed[ball.bin], ball.path[ball.segment].time);
				}
			}
			lights.forEach(({ mesh, material }, i) => {
				mesh.visible = counts[i] > 0;
				mesh.position.y = 187.5 - floor + Math.ceil(counts[i] / 12) * 1.85;
				material.opacity = 0.11 + 0.53 * Math.max(0, 1 - (time - landed[i]) / 0.36) ** 2;
			});
			beads.instanceMatrix.needsUpdate = true;
			return counts;
		},
		draw(yaw: number, pitch: number, spread: number, markers: NodeListOf<HTMLElement>) {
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
			hardware.visible = spread < 0.04;
			sheets.forEach((sheet, i) => {
				sheet.position.z = depths[i] + (i - 1.5) * 105 * spread;
			});
			const distance = Math.max(1300, 1060 / camera.aspect);
			camera.position.z = THREE.MathUtils.lerp(935 / zoom, distance, spread);
			renderer.render(scene, camera);
			if (spread > 0) {
				markers.forEach((marker, i) => {
					const point = new THREE.Vector3(0, -187.5, 0)
						.applyMatrix4(sheets[3 - i].matrixWorld)
						.project(camera);
					marker.style.left = `${(point.x + 1) * 50}%`;
					marker.style.top = `${(1 - point.y) * 50}%`;
				});
			}
		},
	};
}
