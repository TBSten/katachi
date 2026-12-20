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
import { isArchivedVersionPath, isIndexable } from './search-visibility.mjs';
import { archivedVersionOf, unversionPublicPath } from './version-links';

const site = 'https://tbsten.github.io';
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

// 今の版のページの og:image / twitter:image を、そのページ名入りの画像（src/pages/og/）へ向ける。
// 古い版の写しは、astro.config.mjs の `head` のサイト共通の画像（og.png）のまま。
// 画像の URL は絶対 URL（OGP は相対パスを解決しない）。
const pageOgImage = (route: StarlightRouteData) => {
	if (!route.id) return; // トップページ（src/pages/）は共通の og.png
	const pathname = new URL(route.entry.id, 'https://x/').pathname;
	if (isArchivedVersionPath(`${base}${pathname}`)) return;
	const image = `${site}${base}/og/${route.id}.png`;
	const own = (tag: StarlightRouteData['head'][number]) =>
		tag.tag === 'meta' && [tag.attrs?.property, tag.attrs?.name].some((key) => key === 'og:image' || key === 'twitter:image');
	route.head = route.head.filter((tag) => !own(tag));
	route.head.push(
		{ tag: 'meta', attrs: { property: 'og:image', content: image }, content: '' },
		{ tag: 'meta', attrs: { name: 'twitter:image', content: image }, content: '' },
	);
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

	pageOgImage(context.locals.starlightRoute);

	if (!archivedVersionOf(context.url.pathname)) return;
	const route = context.locals.starlightRoute;

	route.entry = { ...route.entry, data: { ...route.entry.data, pagefind: false } };
	fixSidebar(route.sidebar);
});
