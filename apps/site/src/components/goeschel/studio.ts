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
			[0, "#e8f8ff"],
			[0.28, "#669fc7"],
			[0.46, "#0a233d"],
			[0.51, "#05050b"],
			[0.54, "#a0e7ff"],
			[0.63, "#244357"],
			[1, "#0d0c10"],
		] as const)
			grad.addColorStop(stop, color);
		ctx.fillStyle = grad;
		ctx.fillRect(0, 0, 1024, 512);
		ctx.fillStyle = "#fff";
		for (const x of [40, 248, 296, 504, 685, 849]) ctx.fillRect(x, 66, x === 685 ? 108 : 35, 174);
		ctx.fillStyle = "#68d8ff";
		ctx.fillRect(608, 130, 14, 168);
		ctx.fillRect(74, 240, 6, 135);
	});
	map.mapping = THREE.EquirectangularReflectionMapping;
	return map;
}

// Fresnel rim and two broad, oblique reflections on the polished cover.
export function clearAcrylic(tint: number, softbox: THREE.Vector2) {
	return new THREE.ShaderMaterial({
		transparent: true,
		uniforms: { tint: { value: tint }, softbox: { value: softbox } },
		depthWrite: false,
		vertexShader: `
			varying vec3 eye, n;
			void main() {
				vec4 p = modelViewMatrix * vec4(position, 1.);
				eye = -p.xyz;
				n = normalMatrix * normal;
				gl_Position = projectionMatrix * p;
			}`,
		fragmentShader: `
			uniform float tint;
			uniform vec2 softbox;
			varying vec3 eye, n;
			void main() {
				vec3 v = normalize(eye);
				vec3 normal = normalize(n);
				vec3 r = reflect(-v, normal);
				float rim = pow(1. - clamp(dot(v, normal), 0., 1.), 3.);
				vec2 uv = r.xy - softbox;
				float s = uv.x - .48 * uv.y;
				float strip = 1. - smoothstep(.0, .18, abs(s + .46));
				float edge = 1. - smoothstep(.0, .012, abs(s + .56));
				float fill = 1. - smoothstep(.0, .45, abs(s - .33));
				vec3 ice = mix(vec3(.37,.77,1.), vec3(.93,.99,1.), rim + .45 * strip);
				gl_FragColor = vec4(ice, tint + .72*rim + .13*strip + .05*edge + .07*fill);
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

// A soft pool of light at the top of each pile. One shared texture for all six bins.
export function landingLight() {
	return texture(64, 64, (ctx) => {
		const g = ctx.createRadialGradient(32, 32, 0, 32, 32, 32);
		g.addColorStop(0, "#9ceaff");
		g.addColorStop(0.36, "#3fc7ffaa");
		g.addColorStop(1, "#008cff00");
		ctx.fillStyle = g;
		ctx.fillRect(0, 0, 64, 64);
	});
}
