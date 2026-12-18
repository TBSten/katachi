// 検索エンジンに載せるページを決める（KATACHI-499）。
//
// - 載せる: root（/katachi/）の今の版のページだけ。
// - 載せない: 凍結した古い版の写し（/katachi/0.3/...、/katachi/ja/0.3/...）と、main のビルド（/katachi/dev/...）。
//   同じ内容が版の数だけ並ぶと、検索結果に古い版が混ざるため。
//
// 外すやり方は 2 つ。ページの <head> に noindex（src/lib/route-data.ts）、sitemap から除く（astro.config.mjs の filter）。
// astro.config.mjs からも読まれるので、`astro:*` や `import.meta.env` には頼らず、versions.mjs だけを見る。
import { archivedVersionSlugs, base } from './versions.mjs';

const LOCALES = ['ja'];

/**
 * このビルドが開発版（/katachi/dev/）か。docs.yml が `KATACHI_DOCS_BASE=/katachi/dev` を渡す。
 * 手元の `pnpm dev`・`pnpm build`（base は /katachi）は開発版として扱わない。
 */
export const isDevSite = base.endsWith('/dev');

/**
 * 古い版のページか。
 * @param {string} pathname base 付きの絶対パス（`/katachi/ja/0.3/guides/role/`）
 * @param {string} [siteBase]
 */
export function isArchivedVersionPath(pathname, siteBase = base) {
  if (!pathname.startsWith(`${siteBase}/`)) return false;
  const segments = pathname.slice(siteBase.length + 1).split('/');
  const index = LOCALES.includes(segments[0] ?? '') ? 1 : 0;
  return archivedVersionSlugs.includes(segments[index] ?? '');
}

/**
 * 検索エンジンに載せるページか。
 * @param {string} pathname base 付きの絶対パス
 * @param {{ siteBase?: string; devSite?: boolean }} [options]
 */
export function isIndexable(pathname, { siteBase = base, devSite = isDevSite } = {}) {
  return !devSite && !isArchivedVersionPath(pathname, siteBase);
}
