# @jonaylor/goeschel

The interactive 3D Goeschel Board (a pour of 700 balls you can flip, follow and take apart),
shared by the blog post on jonaylor.com and the storefront at goeschelboard.jonaylor.com.

```astro
---
import GoeschelViewer from "@jonaylor/goeschel";
---
<GoeschelViewer fallbackSrc="/compact.svg" />
```

Without WebGL the viewer shows a flat drawing from `fallbackSrc`. Serve it from an endpoint:

```ts
import { compactSvg } from "@jonaylor/goeschel/compact-svg";
export const GET = () => new Response(compactSvg(), { headers: { "Content-Type": "image/svg+xml" } });
```

`@jonaylor/goeschel/bins` exports the bin labels and expected shares. The viewer's text uses the
host page's `--font-mono` and `--font-figtree` variables.
