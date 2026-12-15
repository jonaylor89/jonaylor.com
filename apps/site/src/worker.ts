import { shortlinks } from "./shortlinks";

const shortDomain = "jnay.me";

type Env = {
	ASSETS: {
		fetch(request: Request): Promise<Response>;
	};
};

const goeschelBoardSite = "https://goeschelboard.jonaylor.com";
const movedPaths: Record<string, string> = {
	"/goeschel-board": `${goeschelBoardSite}/`,
	"/goeschel-board/": `${goeschelBoardSite}/`,
	"/goeschel-board/thanks": `${goeschelBoardSite}/thanks`,
	"/goeschel-board/thanks/": `${goeschelBoardSite}/thanks`,
};

function redirect(destination: string, source: URL, status = 302): Response {
	const target = new URL(destination);

	for (const [key, value] of source.searchParams) {
		target.searchParams.append(key, value);
	}

	return Response.redirect(target.toString(), status);
}

export default {
	async fetch(request: Request, env: Env): Promise<Response> {
		const url = new URL(request.url);

		if (url.hostname === `www.${shortDomain}`) {
			url.hostname = shortDomain;
			return Response.redirect(url.toString(), 308);
		}

		if (url.hostname === shortDomain) {
			const destination = shortlinks[url.pathname as keyof typeof shortlinks];

			if (destination) {
				return redirect(destination, url);
			}

			return new Response("Short link not found", { status: 404 });
		}

		// The storefront moved to its own site. The paper and the viewer's drawing stay here.
		const moved = movedPaths[url.pathname];
		if (moved) {
			return redirect(moved, url, 301);
		}

		return env.ASSETS.fetch(request);
	},
};
