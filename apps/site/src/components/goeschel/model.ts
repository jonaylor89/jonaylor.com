import * as THREE from "three";
import { RoundedBoxGeometry } from "three/addons/geometries/RoundedBoxGeometry.js";
import { goeschelBins } from "../../data/goeschel-board";
import { floor, position, pour, stages, total } from "./pour";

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

	const steel = new THREE.MeshPhongMaterial({ color: 0x859cae, specular: 0xffffff, shininess: 24 });
	const edge = new THREE.MeshPhongMaterial({ color: 0x536a7d, specular: 0xadc8dd });
	const glass = new THREE.MeshPhongMaterial({
		color: 0x9cdfff,
		transparent: true,
		opacity: 0.055,
		specular: 0x476077,
		shininess: 50,
		depthWrite: false,
	});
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
	const rim = new THREE.EdgesGeometry(plate, 10);
	for (const z of [-5, -2, 1, 4]) {
		part(plate, z === -5 ? edge : glass, 102.5, 187.5, z);
		const lines = new THREE.LineSegments(
			rim,
			new THREE.LineBasicMaterial({
				color: 0xa6e1ef,
				transparent: true,
				opacity: 0.22,
			})
		);
		lines.position.z = z;
		board.add(lines);
	}

	// Screen-printed markings on the black backing.
	const print = document.createElement("canvas");
	print.width = 820;
	print.height = 1500;
	const ink = print.getContext("2d");
	if (!ink) return;
	ink.scale(4, 4);
	const wash = ink.createLinearGradient(0, 0, 205, 375);
	wash.addColorStop(0, "#243747");
	wash.addColorStop(0.48, "#0c141f");
	wash.addColorStop(1, "#151e2b");
	ink.fillStyle = wash;
	ink.fillRect(0, 0, 205, 375);
	ink.textAlign = "center";
	ink.fillStyle = "#eff8ff";
	ink.font = "bold 11px Georgia";
	ink.fillText("Goeschel", 144, 91);
	ink.font = "5px monospace";
	ink.fillStyle = "#87d9ee";
	ink.fillText("8 0  /  2 0", 144, 101);
	ink.font = "bold 6.8px monospace";
	ink.fillStyle = "#ffda70";
	goeschelBins.forEach((label, i) => {
		ink.fillText(label, 24 + 26 * i, 357);
	});
	const map = new THREE.CanvasTexture(print);
	map.colorSpace = THREE.SRGBColorSpace;
	part(new THREE.PlaneGeometry(201, 371), new THREE.MeshBasicMaterial({ map }), 102.5, 187.5, -3.4);

	const cylinder = new THREE.CylinderGeometry(1, 1, 1, 24).rotateX(Math.PI / 2);
	for (const x of [6, 199]) {
		for (const y of [6, 187.5, 369]) {
			part(cylinder, steel, x, y, 6).scale.set(3.3, 3.3, 1);
			part(cylinder, edge, x, y, 7).scale.set(2.3, 2.3, 1.4);
			part(new THREE.BoxGeometry(3, 0.6, 0.5), steel, x, y, 7.7).rotation.z = x + y;
		}
	}
	const rail = new THREE.BoxGeometry(1, 1, 6);
	function wall(x: number, y: number, u: number, v: number) {
		const bar = part(rail, edge, (x + u) / 2, (y + v) / 2, 0);
		bar.scale.x = Math.hypot(u - x, v - y);
		bar.rotation.z = Math.atan2(y - v, u - x);
	}
	wall(11, floor, 193, floor);
	wall(11, 29, 11, floor);
	wall(193, 14, 193, floor);
	wall(11, 29, 22, 40);
	wall(26, 40, 193, 31.65);
	const red = new THREE.MeshBasicMaterial({ color: 0xff5848 });
	const knife = new THREE.ConeGeometry(2, 5, 12);
	const pegs = new THREE.InstancedMesh(cylinder, steel, 90);
	board.add(pegs);
	let peg = 0;
	for (const { x, y } of stages) {
		for (let row = 0; row < 5; row++) {
			for (let i = 0; i <= row; i++) {
				pegs.setMatrixAt(
					peg++,
					new THREE.Matrix4()
						.makeScale(0.9, 0.9, 6)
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
	const matrix = new THREE.Matrix4();
	let balls = pour();
	const counts = goeschelBins.map(() => 0);
	return {
		reset() {
			balls = pour();
		},
		update(time: number) {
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
			renderer.render(scene, camera);
		},
	};
}
