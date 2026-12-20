import { describe, expect, it } from 'vitest';
import { createLastmodSerializer, sourceFileOf } from '../src/lib/sitemap-lastmod.mjs';

const files = new Set([
	'src/content/docs/index.mdx',
	'src/content/docs/guides/role.mdx',
	'src/content/docs/recipes/index.mdx',
	'src/content/docs/ja/guides/role.mdx',
]);
const exists = (file: string) => files.has(file);

describe('sourceFileOf（ページ URL → 元ファイル）', () => {
	it('ページ・index・日本語を探す', () => {
		expect(sourceFileOf('/katachi/guides/role/', '/katachi', exists)).toBe('src/content/docs/guides/role.mdx');
		expect(sourceFileOf('/katachi/recipes/', '/katachi', exists)).toBe('src/content/docs/recipes/index.mdx');
		expect(sourceFileOf('/katachi/', '/katachi', exists)).toBe('src/content/docs/index.mdx');
		expect(sourceFileOf('/katachi/ja/guides/role/', '/katachi', exists)).toBe('src/content/docs/ja/guides/role.mdx');
	});

	it('元ファイルが無い URL・base の外は undefined', () => {
		expect(sourceFileOf('/katachi/nothing/', '/katachi', exists)).toBeUndefined();
		expect(sourceFileOf('/other/guides/role/', '/katachi', exists)).toBeUndefined();
	});
});

describe('createLastmodSerializer', () => {
	const item = { url: 'https://tbsten.github.io/katachi/guides/role/' };

	it('git の最終コミット日時を lastmod に入れる', () => {
		const serialize = createLastmodSerializer({
			siteBase: '/katachi',
			exists,
			shallow: false,
			lastCommitDateOf: () => '2026-12-01T00:00:00.000Z',
		});
		expect(serialize(item)).toEqual({ ...item, lastmod: '2026-12-01T00:00:00.000Z' });
	});

	it('日時が取れない・元ファイルが無いページには付けない', () => {
		const none = createLastmodSerializer({ siteBase: '/katachi', exists, shallow: false, lastCommitDateOf: () => undefined });
		expect(none(item)).toEqual(item);
		const missing = { url: 'https://tbsten.github.io/katachi/nothing/' };
		const serialize = createLastmodSerializer({ siteBase: '/katachi', exists, shallow: false, lastCommitDateOf: () => 'x' });
		expect(serialize(missing)).toEqual(missing);
	});

	it('shallow clone では何も付けない（全ページが同じ日付になるため）', () => {
		const serialize = createLastmodSerializer({ siteBase: '/katachi', exists, shallow: true, lastCommitDateOf: () => 'x' });
		expect(serialize(item)).toEqual(item);
	});
});
