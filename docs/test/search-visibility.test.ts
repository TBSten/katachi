import { describe, expect, it } from 'vitest';
import { isArchivedVersionPath, isIndexable } from '../src/lib/search-visibility.mjs';

describe('isIndexable（検索エンジンに載せるページ）', () => {
	it('root の今の版のページは載せる', () => {
		expect(isIndexable('/katachi/', { siteBase: '/katachi', devSite: false })).toBe(true);
		expect(isIndexable('/katachi/guides/role/', { siteBase: '/katachi', devSite: false })).toBe(true);
		expect(isIndexable('/katachi/ja/guides/role/', { siteBase: '/katachi', devSite: false })).toBe(true);
	});

	it('凍結した古い版の写しは載せない（英語・日本語とも）', () => {
		expect(isIndexable('/katachi/0.3/guides/role/', { siteBase: '/katachi', devSite: false })).toBe(false);
		expect(isIndexable('/katachi/ja/0.2/guides/role/', { siteBase: '/katachi', devSite: false })).toBe(false);
		expect(isIndexable('/katachi/0.4/', { siteBase: '/katachi', devSite: false })).toBe(false);
	});

	it('開発版（/katachi/dev/）のビルドは全部載せない', () => {
		expect(isIndexable('/katachi/dev/guides/role/', { siteBase: '/katachi/dev', devSite: true })).toBe(false);
		expect(isIndexable('/katachi/dev/ja/', { siteBase: '/katachi/dev', devSite: true })).toBe(false);
	});

	it('版の slug に似たページ名は古い版と見なさない', () => {
		expect(isArchivedVersionPath('/katachi/0.3x/', '/katachi')).toBe(false);
		expect(isArchivedVersionPath('/katachi/guides/0.3/', '/katachi')).toBe(false);
	});
});
