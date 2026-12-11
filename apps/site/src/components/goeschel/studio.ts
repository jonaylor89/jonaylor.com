import * as THREE from "three";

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
 float strip=1.-smoothstep(.0,.19,abs(s+.47));
 float edge=1.-smoothstep(.0,.023,abs(s-.35));
 gl_FragColor=vec4(.78,.89,1.,.008+.65*f+.16*strip+.06*edge);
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

export function recesses(profile: string, pegs: { x: number; y: number }[]) {
	return texture(820, 1500, (ctx) => {
		ctx.scale(4, 4);
		const wash = ctx.createLinearGradient(0, 0, 205, 375);
		wash.addColorStop(0, "#fdfbf3");
		wash.addColorStop(1, "#d2d5d8");
		ctx.fillStyle = wash;
		ctx.fillRect(0, 0, 205, 375);
		ctx.shadowColor = "#221204b0";
		ctx.shadowOffsetX = 2;
		ctx.shadowOffsetY = 5;
		ctx.shadowBlur = 9;
		ctx.fillStyle = "#9e7949";
		ctx.fill(new Path2D(profile), "evenodd");
		ctx.fillStyle = "#353431";
		ctx.shadowBlur = 4;
		for (const { x, y } of pegs) {
			ctx.beginPath();
			ctx.arc(x, y, 1.6, 0, Math.PI * 2);
			ctx.fill();
		}
	});
}
