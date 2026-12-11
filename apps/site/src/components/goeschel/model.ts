import * as THREE from "three";
import { RoundedBoxGeometry } from "three/addons/geometries/RoundedBoxGeometry.js";
import { goeschelBins } from "../../data/goeschel-board";
import { bolts, outline, pegCenters, pegSheet, plateGeometry, plateShape } from "./plate";
import { position, pour, total } from "./pour";
import { clearAcrylic, contactShadows, floorShadow, studio } from "./studio";

export function model(canvas: HTMLCanvasElement) {
	const context = canvas.getContext("webgl2", { alpha: true, antialias: true });
	if (!context) return;
	const renderer = new THREE.WebGLRenderer({ canvas, context, alpha: true });
	const scene = new THREE.Scene();
	const camera = new THREE.PerspectiveCamera(25, 1, 1, 2000);
	camera.position.z = 935;
	const board = new THREE.Group();
	const shadow = floorShadow();
	scene.add(board, shadow, new THREE.HemisphereLight(0xfffdf7, 0xaba49d, 1.15));
	function light(x: number, y: number, color: number) {
		const lamp = new THREE.DirectionalLight(color, 2.3);
		lamp.position.set(x, y, 4);
		scene.add(lamp);
	}
	light(-4, 6, 0xffffff);
	light(5, -2, 0xe1e5ed);

	const envMap = studio();
	const steel = new THREE.MeshPhongMaterial({
		color: 0xa9a8a5,
		envMap,
		combine: THREE.MixOperation,
		reflectivity: 0.84,
		specular: 0xffffff,
		shininess: 54,
	});
	const edge = new THREE.MeshPhongMaterial({
		color: 0x747576,
		envMap,
		combine: THREE.MixOperation,
		reflectivity: 0.52,
		specular: 0xfffdf6,
		shininess: 40,
	});
	const black = new THREE.MeshPhongMaterial({ color: 0x101012, specular: 0x272727, shininess: 55 });
	const pegMaterial = new THREE.MeshPhongMaterial({
		color: 0x888888,
		specular: 0xffffff,
		envMap,
		combine: THREE.MixOperation,
		reflectivity: 0.55,
		shininess: 36,
	});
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
	const path = plateShape();
	const occlusion = part(
		new THREE.PlaneGeometry(205, 375),
		new THREE.MeshBasicMaterial({
			map: contactShadows(outline(path), pegCenters),
			transparent: true,
			depthWrite: false,
			opacity: 0.78,
		}),
		102.5,
		187.5,
		-1.45
	);
	occlusion.renderOrder = -1;
	const sheets = [
		part(plain, black, 102.5, 187.5, -4.5),
		part(plateGeometry(pegSheet(), 2), black, 102.5, 187.5, -2.5),
		part(plateGeometry(path, 3), clearAcrylic(0.052, softbox), 102.5, 187.5, 0),
		part(plain, clearAcrylic(0.004, softbox), 102.5, 187.5, 2.5),
	];
	board.add(...sheets);
	const depths = sheets.map((sheet) => sheet.position.z);
	sheets.forEach((sheet, i) => {
		const lines = new THREE.LineSegments(
			new THREE.EdgesGeometry(sheet.geometry, 16),
			new THREE.LineBasicMaterial({
				color: i < 2 ? 0xacaeab : 0xe0e4de,
				transparent: true,
				opacity: i < 2 ? 0.24 : 0.26,
			})
		);
		sheet.add(lines);
	});
	const cylinder = new THREE.CylinderGeometry(1, 1, 1, 24).rotateX(Math.PI / 2);
	const groove = new THREE.BoxGeometry(2.75, 0.42, 0.12);
	const head = new THREE.LatheGeometry(
		[
			new THREE.Vector2(0, -0.55),
			new THREE.Vector2(1.85, -0.55),
			new THREE.Vector2(1.85, 0.1),
			new THREE.Vector2(1.55, 0.48),
			new THREE.Vector2(1.25, 0.56),
			new THREE.Vector2(0, 0.56),
		],
		32
	).rotateX(Math.PI / 2);
	const nut = new THREE.CylinderGeometry(2.3, 2.3, 1.4, 6).rotateX(Math.PI / 2);
	for (const [x, y] of bolts) {
		part(cylinder, edge, x, y, 3.75).scale.set(2.45, 2.45, 0.5);
		part(head, steel, x, y, 4.55);
		part(groove, black, x, y, 5.13).rotation.z = x + y;
		part(nut, edge, x, y, -6.2).rotation.z = x + y;
	}
	const pegs = new THREE.InstancedMesh(
		new THREE.LatheGeometry(
			[
				new THREE.Vector2(0, -0.5),
				new THREE.Vector2(1, -0.5),
				new THREE.Vector2(1, 0.435),
				new THREE.Vector2(0.92, 0.482),
				new THREE.Vector2(0.79, 0.497),
				new THREE.Vector2(0.74, 0.494),
				new THREE.Vector2(0.68, 0.5),
				new THREE.Vector2(0, 0.5),
			],
			36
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
	// Replay a real trajectory from this pour. Prefer a ball in the last bin.
	const gold = part(
		new THREE.SphereGeometry(1, 32, 24),
		new THREE.MeshPhongMaterial({
			color: 0xffb932,
			envMap,
			reflectivity: 0.65,
			emissive: 0x501800,
			shininess: 18,
			specular: 0xffffff,
		}),
		0,
		0,
		0
	);

	const trail = new THREE.InstancedMesh(
		new THREE.SphereGeometry(1, 8, 6),
		new THREE.MeshBasicMaterial({ color: 0xedbc5e, transparent: true, opacity: 0.69 }),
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
				if (ball.segment === ball.path.length - 1) {
					counts[ball.bin]++;
				}
			}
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
			shadow.visible = zoom === 1 && spread < 1;
			shadow.position
				.set(0, -188, -187.5 * Math.sin(pitch) * Math.sign(Math.cos(pitch)))
				.applyAxisAngle(new THREE.Vector3(0, 1, 0), yaw);
			shadow.rotation.set(-Math.PI / 2, yaw, 0, "YXZ");
			shadow.material.opacity = (1 - spread) * Math.abs(Math.cos(pitch)) ** 14;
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
