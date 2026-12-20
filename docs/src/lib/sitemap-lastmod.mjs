// sitemap の `<lastmod>`（KATACHI-504）。ページの元ファイルの、git での最後のコミット日時を返す。
//
// - ページ URL（`/katachi/guides/role/`）→ 元ファイル（`src/content/docs/guides/role.mdx`）を探し、
//   `git log -1 --format=%cI -- <file>` の日時を使う。
// - 日時が取れないページ（元ファイルが無い・git の履歴が無い）は lastmod を付けない。
//   間違った日付を出すより、省くほうが検索エンジンに害が無い。
// - CI のビルドは履歴が要る。shallow clone だと全ページが「最後に clone したコミットの日時」になるので、
//   shallow のときは何も付けずに警告する（.github/workflows/docs.yml の build は fetch-depth: 0）。
import { execFileSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { base } from './versions.mjs';

const docsRoot = fileURLToPath(new URL('../../', import.meta.url));
const contentRoot = 'src/content/docs';
const EXTENSIONS = ['.mdx', '.md'];

/**
 * ページの URL のパスから元ファイル（docs/ からの相対）を探す。
 * 古い版の写し（`0.3/…`）と開発版は sitemap に入らないが、見つかれば同じ規則で引ける。
 * @param {string} pathname base 付きの絶対パス（`/katachi/ja/guides/role/`）
 * @param {string} [siteBase]
 * @param {(file: string) => boolean} [exists]
 * @returns {string | undefined}
 */
export function sourceFileOf(pathname, siteBase = base, exists = (file) => existsSync(`${docsRoot}${file}`)) {
  if (!pathname.startsWith(`${siteBase}/`) && pathname !== siteBase) return undefined;
  const rest = pathname.slice(siteBase.length).replace(/^\/+|\/+$/g, '');
  const candidates = rest === '' ? ['index'] : [rest, `${rest}/index`];
  // 日本語は `ja/` の下に写しがある（URL と置き場の並びが同じ）。
  for (const candidate of candidates) {
    for (const extension of EXTENSIONS) {
      const file = `${contentRoot}/${candidate}${extension}`;
      if (exists(file)) return file;
    }
  }
  return undefined;
}

/** @param {string} file */
function lastCommitDate(file) {
  try {
    const out = execFileSync('git', ['log', '-1', '--format=%cI', '--', file], {
      cwd: docsRoot,
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
    }).trim();
    return out === '' ? undefined : new Date(out).toISOString();
  } catch {
    return undefined;
  }
}

function isShallow() {
  try {
    return (
      execFileSync('git', ['rev-parse', '--is-shallow-repository'], {
        cwd: docsRoot,
        encoding: 'utf8',
        stdio: ['ignore', 'pipe', 'ignore'],
      }).trim() === 'true'
    );
  } catch {
    return false;
  }
}

/**
 * `@astrojs/sitemap` の `serialize` に渡す関数を作る。
 * @param {{ lastCommitDateOf?: (file: string) => string | undefined; shallow?: boolean; siteBase?: string; exists?: (file: string) => boolean }} [options]
 */
export function createLastmodSerializer({
  lastCommitDateOf = lastCommitDate,
  shallow = isShallow(),
  siteBase = base,
  exists,
} = {}) {
  let warned = false;
  return (/** @type {{ url: string }} */ item) => {
    if (shallow) {
      if (!warned) {
        warned = true;
        console.warn('[sitemap] git の履歴が浅い（shallow clone）ので lastmod を付けません。fetch-depth: 0 で clone してください。');
      }
      return item;
    }
    const file = sourceFileOf(new URL(item.url).pathname, siteBase, exists);
    const lastmod = file ? lastCommitDateOf(file) : undefined;
    return lastmod ? { ...item, lastmod } : item;
  };
}
