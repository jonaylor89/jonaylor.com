import * as THREE from "three";
import { goeschelBins } from "../../data/goeschel-board";
import { stages } from "./pour";

function texture(w: number, h: number, paint: (ctx: CanvasRenderingContext2D) => void) {
	const image = document.createElement("canvas");
	image.width = w;
	image.height = h;
	const ctx = image.getContext("2d");
	if (!ctx) throw new Error("Canvas unavailable");
	paint(ctx);
	const map = new THREE.CanvasTexture(image);
	map.colorSpace = THREE.SRGBColorSpace;
	return map;
}

// A small studio panorama. The softboxes move across the chrome as the
// viewer turns the board, including at the scale of a single ball.
export function studio() {
	const map = texture(1024, 512, (ctx) => {
		const grad = ctx.createLinearGradient(0, 0, 0, 512);
		for (const [stop, color] of [
			[0, "#ede6dd"],
			[0.28, "#7e93ad"],
			[0.46, "#141827"],
			[0.51, "#05050b"],
			[0.54, "#e7d9b8"],
			[0.63, "#49403b"],
			[1, "#0d0c10"],
		] as const)
			grad.addColorStop(stop, color);
		ctx.fillStyle = grad;
		ctx.fillRect(0, 0, 1024, 512);
		ctx.fillStyle = "#fff";
		for (const x of [40, 248, 296, 504, 685, 849]) ctx.fillRect(x, 66, x === 685 ? 108 : 35, 174);
		ctx.fillStyle = "#ffe0a1";
		ctx.fillRect(608, 130, 14, 168);
		ctx.fillRect(74, 240, 6, 135);
	});
	map.mapping = THREE.EquirectangularReflectionMapping;
	return map;
}

export function dial() {
	return texture(1640, 3000, (ink) => {
		ink.scale(8, 8);
		const wash = ink.createLinearGradient(0, 0, 205, 375);
		wash.addColorStop(0, "#252731");
		wash.addColorStop(0.4, "#101219");
		wash.addColorStop(1, "#1c1b20");
		ink.fillStyle = wash;
		ink.fillRect(0, 0, 205, 375);
		ink.lineWidth = 0.4;
		ink.strokeStyle = "#ac9060";
		ink.beginPath();
		ink.roundRect(7, 7, 191, 361, 4);
		ink.stroke();
		ink.textAlign = "center";
		ink.fillStyle = "#f9e3b3";
		ink.font = "italic 16px Georgia";
		ink.fillText("Goeschel", 141, 87);
		ink.font = "4px monospace";
		ink.fillText("P A R E T O    /    8 0 : 2 0", 141, 98);
		// The survival curve engraved above the name.
		for (let i = 0; i < 7; i++) ink.fillRect(130 + i * 3.4, 68, 2.4, -14 * 0.58 ** i);
		ink.font = "bold 6.5px monospace";
		goeschelBins.forEach((label, i) => {
			ink.fillText(label, 24 + 26 * i, 358);
			for (let k = 0; k < 5; k++) ink.fillRect(14 + 26 * i + k * 4, 348, 0.4, k === 2 ? 2 : 1);
		});
		stages.forEach(({ x, y }, i) => {
			ink.fillStyle = "#c6b290";
			ink.font = "4px monospace";
			ink.fillText(`0${i + 1}`, x + 19, y + 16);
			ink.fillStyle = "#ffffff38";
			for (let j = y + 42; j < 340; j += 5) ink.fillRect(x - 11, j, j % 25 === 0 ? 2.6 : 1.3, 0.3);
			ink.shadowColor = "#000";
			ink.shadowBlur = 8;
			ink.fillStyle = "#0007";
			for (let row = 0; row < 5; row++)
				for (let col = 0; col <= row; col++) {
					ink.beginPath();
					ink.arc(x + 4 * col - 2 * row + 0.2, y + row * 5 + 0.4, 0.86, 0, 2 * Math.PI);
					ink.fill();
				}
			ink.shadowBlur = 0;
		});
	});
}

// Fresnel rim and two broad, oblique reflections on the polished cover.
export function cover() {
	return new THREE.ShaderMaterial({
		transparent: true,
		depthWrite: false,
		vertexShader: `
 varying vec3 eye, n;
 void main(){
 vec4 p=modelViewMatrix*vec4(position,1.);
 eye=-p.xyz;
 n=normalMatrix*normal;
 gl_Position=projectionMatrix*p;
 }`,
		fragmentShader: `
 varying vec3 eye,n;
 void main(){
 vec3 v=normalize(eye);
 vec3 normal=normalize(n);
 vec3 r=reflect(-v,normal);
 float f=pow(1.-clamp(dot(v,normal),0.,1.),3.);
 float s=r.x-.52*r.y;
 float strip=1.-smoothstep(.0,.19,abs(s+.58));
 float edge=1.-smoothstep(.0,.023,abs(s-.35));
 gl_FragColor=vec4(.78,.89,1.,.008+.65*f+.075*strip+.045*edge);
 }`,
	});
}

export function glow() {
	const map = texture(128, 128, (ctx) => {
		const g = ctx.createRadialGradient(64, 64, 0, 64, 64, 64);
		g.addColorStop(0, "#ffcd57");
		g.addColorStop(0.32, "#ff990078");
		g.addColorStop(1, "#ff940000");
		ctx.fillStyle = g;
		ctx.fillRect(0, 0, 128, 128);
	});
	const halo = new THREE.Sprite(
		new THREE.SpriteMaterial({ map, blending: THREE.AdditiveBlending, depthWrite: false })
	);
	halo.scale.setScalar(8);
	return halo;
}
