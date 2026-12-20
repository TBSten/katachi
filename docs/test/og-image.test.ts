import sharp from 'sharp';
import { expect, test } from 'vitest';
import { OG_HEIGHT, OG_WIDTH, renderOgImage } from '../src/lib/og-image';

test('ページ名入りの OG 画像は 1200×630 の PNG になる', async () => {
	for (const title of ['Role', 'Layout システムでディレクトリ構成を厳守させる', 'あ'.repeat(80)]) {
		const meta = await sharp(await renderOgImage(title)).metadata();
		expect([meta.format, meta.width, meta.height]).toEqual(['png', OG_WIDTH, OG_HEIGHT]);
	}
});
