# Unified Site - jonaylor.com

This is a unified Astro site that combines:
- **Main website** (`/`) - Previously `www` at jonaylor.com
- **Blog** (`/blog`) - Previously `blog` at blog.jonaylor.com
- **Projects/Links** (`/links`) - Previously `linktree` at bio.jonaylor.com

## Routes

| Path | Description |
|------|-------------|
| `/` | Homepage with intro, talks, and contact info |
| `/projects` | Simple list of projects by category |
| `/blog` | Blog listing page |
| `/blog/[slug]` | Individual blog posts |
| `/blog/rss.xml` | RSS feed |
| `/links` | Linktree-style social links page |
| `/user-manual` | Working style and preferences |
| `/needle-movers` | Big ideas |

## Development

```bash
# From monorepo root
pnpm --filter site dev

# Or from this directory
pnpm dev
```

## Build

```bash
pnpm --filter site build
```

## Analytics

The shared `BaseLayout.astro` loads Plausible's outbound-link tracking extension for
`jonaylor.com`. External links (including GitHub, social profiles, booking links,
and other subdomains) emit `Outbound Link: Click` with the destination in the `url`
property. Internal links remain ordinary pageviews.

In Plausible, add a custom-event goal named **`Outbound Link: Click`** if it is not
already present. Select that goal to inspect destination URLs and the pages and
referrers driving clicks. Tracking starts after deployment; it is not retroactive.
Outbound events count toward Plausible's billable usage. Localhost is not tracked.

## Content

Blog posts are in `src/content/posts/` as MDX files.
Project links are in `src/content/links/` as JSON files.

## Redirects

Old domains redirect to the new structure:
- `blog.jonaylor.com/*` → `jonaylor.com/blog/*`
- `bio.jonaylor.com/*` → `jonaylor.com/links/*`

**Source of truth:** `redirects.json`

To generate config for a different provider:
```bash
npx tsx scripts/generate-redirects.ts netlify    # or cloudflare, nginx
```

### Vercel Setup

1. Add `blog.jonaylor.com` and `bio.jonaylor.com` as domains in Vercel project settings
2. The `vercel.json` handles redirects at the edge

### Other Providers

Run the generator script and configure domain aliases in your provider's dashboard.

## jnay.me short links

`jnay.me` is served by the same Cloudflare Worker as this site. Its short-link registry is [`src/shortlinks.ts`](src/shortlinks.ts): add a path and its absolute destination URL, then deploy.

```ts
"/cv": "https://jonaylor.com/resume",
```

- `https://jnay.me/cv` sends a 302 redirect, so destinations can be changed later.
- Incoming query parameters are retained (for example, UTM campaign parameters).
- `www.jnay.me` permanently redirects to `jnay.me`; unknown short links return 404.

The `jnay.me` zone must be active in the same Cloudflare account before deploying. Deploy from the repository root with:

```bash
pnpm --filter site deploy
```

## Stack

- [Astro](https://astro.build) - Static site generator
- [Tailwind CSS](https://tailwindcss.com) - Styling
- [MDX](https://mdxjs.com) - Blog posts with components
