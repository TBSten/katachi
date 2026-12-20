/**
 * Starlight のルートミドルウェア（astro.config.mjs の `routeMiddleware`）。古い版のページだけに効く。
 *
 * - 検索の索引から外す。検索は starlight-theme-nova のものを使っていて版で絞れないので、
 *   入れると同じページが最新版と v0.2 で二重に出る。古い版のページでも検索は最新版を引く。
 * - サイドバーの public/ 行きのリンク（API リファレンス）を最新のものへ向け直す。
 *   starlight-versions は写しのサイドバーの `link` にも版の区切りを足すので、そのままだと
 *   `/katachi/0.2/api-docs/` という無いページを指す。public/ の下は版を持たない。
 *
 * - 古い版と /dev/ のページには `<meta name="robots" content="noindex">` を付ける（sitemap からの除外は astro.config.mjs）。
 *   noindex が効くには検索エンジンがページを読めないといけないので、robots.txt では塞がない。
 *
 * 本文の中のリンクは src/middleware.ts が直す（描画後の HTML でないと届かないため）。
 */
import { defineRouteMiddleware, type StarlightRouteData } from '@astrojs/starlight/route-data';
import { isIndexable } from './search-visibility.mjs';
import { archivedVersionOf, unversionPublicPath } from './version-links';

const base = import.meta.env.BASE_URL.replace(/\/$/, '');
const isHomePath = (pathname: string) => {
	const path = pathname.replace(/\/$/, '');
	return path === base || path === `${base}/ja`;
};

type SidebarEntry = StarlightRouteData['sidebar'][number];

const fixSidebar = (entries: SidebarEntry[]) => {
	for (const entry of entries) {
		if (entry.type === 'group') fixSidebar(entry.entries);
		else entry.href = unversionPublicPath(entry.href) ?? entry.href;
	}
};

export const onRequest = defineRouteMiddleware(async (context, next) => {
	// starlight-versions のミドルウェア（サイドバーを版ごとに切り替える）の後に手を入れる。
	await next();

	// トップだけ og:type を website にする（Starlight は全ページに article を出す）。
	if (isHomePath(context.url.pathname)) {
		for (const tag of context.locals.starlightRoute.head) {
			if (tag.tag === 'meta' && tag.attrs?.property === 'og:type') tag.attrs.content = 'website';
		}
	}

	if (!isIndexable(context.url.pathname)) {
		context.locals.starlightRoute.head.push({ tag: 'meta', attrs: { name: 'robots', content: 'noindex' }, content: '' });
	}

	if (!archivedVersionOf(context.url.pathname)) return;
	const route = context.locals.starlightRoute;

	route.entry = { ...route.entry, data: { ...route.entry.data, pagefind: false } };
	fixSidebar(route.sidebar);
});
