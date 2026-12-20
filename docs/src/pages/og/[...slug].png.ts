import type { APIRoute, GetStaticPaths } from 'astro';
import { getCollection } from 'astro:content';
import { renderOgImage } from '../../lib/og-image';
import { isArchivedVersionPath } from '../../lib/search-visibility.mjs';
import { base } from '../../lib/versions.mjs';

// ページごとの OG 画像（KATACHI-507）。今の版のページだけ作る。
// 古い版の写しは、サイト共通の og.png のまま（凍結していて、検索にも載せない）。
export const getStaticPaths = (async () => {
	const entries = await getCollection('docs');
	return entries
		.filter((entry) => !isArchivedVersionPath(`${base}/${entry.id}/`))
		.map((entry) => ({ params: { slug: entry.id }, props: { title: entry.data.title } }));
}) satisfies GetStaticPaths;

export const GET: APIRoute = async ({ props }) =>
	new Response(new Uint8Array(await renderOgImage(props.title)), { headers: { 'Content-Type': 'image/png' } });
