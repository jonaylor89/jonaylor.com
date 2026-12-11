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

// Window, flags and tabletop reflected in the polished hardware.
export function studio() {
	const map = texture(1024, 512, (ctx) => {
		const gradient = ctx.createLinearGradient(0, 0, 0, 512);
		for (const [stop, color] of [
			[0, "#bfc0be"],
			[0.3, "#3a3b3e"],
			[0.46, "#151515"],
			[0.52, "#090908"],
			[0.535, "#e8e5de"],
			[0.61, "#a49f96"],
			[1, "#383734"],
		] as const)
			gradient.addColorStop(stop, color);
		ctx.fillStyle = gradient;
		ctx.fillRect(0, 0, 1024, 512);
		ctx.fillStyle = "#fffef9";
		for (const x of [32, 99, 520, 587, 788]) ctx.fillRect(x, 55, 62, 173);
		ctx.fillStyle = "#f3f5fa";
		ctx.fillRect(352, 100, 18, 216);
		ctx.fillRect(923, 110, 9, 180);
		ctx.fillStyle = "#151516";
		ctx.fillRect(700, 80, 50, 350);
		ctx.fillRect(180, 120, 112, 238);
	});
	map.mapping = THREE.EquirectangularReflectionMapping;
	return map;
}

// The faces mostly transmit light. The milled edges pick up the softboxes
// and reflect the darker room between them as the viewing angle changes.
export function clearAcrylic(tint: number, softbox: THREE.Vector2) {
	return new THREE.ShaderMaterial({
		transparent: true,
		depthWrite: false,
		uniforms: { tint: { value: tint }, softbox: { value: softbox } },
		vertexShader: `
			varying vec3 eye, n, local;
			varying float bevel;
			void main(){
				vec4 p=modelViewMatrix*vec4(position,1.);
				eye=-p.xyz;
				n=normalMatrix*normal;
				local=position;
				bevel=1.-abs(normal.z);
				gl_Position=projectionMatrix*p;
			}`,
		fragmentShader: `
			uniform float tint;
			uniform vec2 softbox;
			varying vec3 eye,n,local;
			varying float bevel;
			float panel(vec2 p,vec2 size,float blur){
				vec2 d=abs(p)-size;
				return 1.-smoothstep(-blur,blur,max(d.x,d.y));
			}
			void main(){
				vec3 v=normalize(eye);
				vec3 normal=normalize(n);
				vec3 r=reflect(-v,normal);
				float f=.039+.961*pow(1.-clamp(dot(v,normal),0.,1.),5.);
				vec2 uv=r.xy-softbox;
				uv.x-=uv.y*.58;
				float window=panel(uv+vec2(.81,-.24),vec2(.135,.31),.028);
				float flag=panel(uv-vec2(.38,.12),vec2(.024,.65),.014);
				float bounce=smoothstep(.28,.74,-r.y);
				float glint=pow(max(0.,dot(r,normalize(vec3(-.6,.5,.55)))),24.);

				float grain=fract(sin(dot(floor(local.xy*8.),vec2(12.9898,78.233)))*43758.5453);
				float light=.36+.28*r.y+.4*window+.46*flag+.36*bounce+.38*glint;
				vec3 reflected=mix(vec3(.98,.976,.955),vec3(light,light+.02,light+.018),bevel);
				float alpha=tint+.006*grain+.125*window+.14*flag+.042*glint+.045*bounce;
				gl_FragColor=vec4(reflected,clamp(alpha+f*.58+bevel*.71,0.,.96));
			}`,
	});
}

// Soft contact and a wider, feathered shadow cast away from the key light.
// The floor plane stays horizontal as the viewer rotates the board.
export function floorShadow() {
	const map = texture(1024, 512, (ctx) => {
		ctx.fillStyle = "#12100f";
		for (const [blur, alpha, x, y, w, h] of [
			[54, 0.35, 270, 95, 550, 160],
			[22, 0.52, 238, 206, 550, 58],
			[6, 0.9, 248, 244, 528, 24],
		]) {
			ctx.filter = `blur(${blur}px)`;
			ctx.globalAlpha = alpha;
			ctx.fillRect(x, y, w, h);
		}
	});
	const mesh = new THREE.Mesh(
		new THREE.PlaneGeometry(400, 260),
		new THREE.MeshBasicMaterial({ map, transparent: true, depthWrite: false })
	);
	mesh.rotation.x = -Math.PI / 2;
	mesh.renderOrder = -1;
	return mesh;
}

// Bake the static occlusion once. The machined openings and the peg seats
// cast narrow shadows on the black sheet directly beneath them.
export function contactShadows(profile: string, pegs: { x: number; y: number }[]) {
	return texture(820, 1500, (ctx) => {
		ctx.scale(4, 4);
		ctx.shadowBlur = 5;
		ctx.shadowOffsetX = 2;
		ctx.shadowOffsetY = 3;
		ctx.shadowColor = "#000";
		ctx.lineWidth = 0.52;
		ctx.stroke(new Path2D(profile));
		for (const { x, y } of pegs) {
			ctx.beginPath();
			ctx.arc(x, y, 1.75, 0, 2 * Math.PI);
			ctx.fill();
		}
	});
}
