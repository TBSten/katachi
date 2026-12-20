/**
 * ページごとの OG 画像（ページ名入り）を作る（KATACHI-507）。
 *
 * - 画像は `src/pages/og/[...slug].png.ts` がビルド時に PNG（1200×630）にする。<head> の
 *   `og:image` は `src/lib/route-data.ts` が、そのページの画像へ向ける。
 * - 絵は satori で SVG にし、sharp で PNG にする。フォントは `@fontsource/noto-sans-jp` の
 *   woff を読む。実行する環境のフォントには頼らないので、CI でも手元でも同じ画像になる。
 * - 見た目は `public/og.png`（サイト共通の画像）に揃える。背景 #a2ccf7、白い文字。
 */
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import satori from 'satori';
import sharp from 'sharp';

export const OG_WIDTH = 1200;
export const OG_HEIGHT = 630;

const require = createRequire(import.meta.url);
const font = (file: string) => readFileSync(require.resolve(`@fontsource/noto-sans-jp/files/${file}`));

let fonts: { name: string; data: Buffer; weight: 700; style: 'normal' }[] | undefined;
const loadFonts = () =>
	(fonts ??= ['noto-sans-jp-japanese-700-normal.woff', 'noto-sans-jp-latin-700-normal.woff'].map((file) => ({
		name: 'Noto Sans JP',
		data: font(file),
		weight: 700 as const,
		style: 'normal' as const,
	})));

// 長いタイトルは字を小さくして 3 行に収める。
const titleSize = (title: string) => {
	const length = [...title].length;
	if (length <= 16) return 88;
	if (length <= 28) return 72;
	if (length <= 44) return 58;
	return 48;
};

const el = (type: string, style: Record<string, unknown>, children?: unknown) => ({
	type,
	props: { style, children },
});

const mark = {
	type: 'svg',
	props: {
		width: 88,
		height: 88,
		viewBox: '0 0 512 512',
		children: [
			{ type: 'path', props: { d: 'M96 160h60v28h-32v136h32v28H96z', fill: '#fff' } },
			{ type: 'rect', props: { x: 218, y: 218, width: 76, height: 76, fill: '#fff' } },
			{ type: 'path', props: { d: 'M416 352h-60v-28h32V188h-32v-28h60z', fill: '#fff' } },
		],
	},
};

/** ページ名入りの OG 画像（PNG）を作る。 */
export async function renderOgImage(title: string): Promise<Buffer> {
	const tree = el(
		'div',
		{
			width: OG_WIDTH,
			height: OG_HEIGHT,
			display: 'flex',
			flexDirection: 'column',
			justifyContent: 'space-between',
			padding: '72px 80px',
			boxSizing: 'border-box',
			background: '#a2ccf7',
			color: '#fff',
			fontFamily: 'Noto Sans JP',
		},
		[
			el('div', { display: 'flex', alignItems: 'center', gap: 24, fontSize: 44 }, [mark, el('div', { display: 'flex' }, 'katachi')]),
			el('div', { display: 'flex', width: 1040, fontSize: titleSize(title), lineHeight: 1.3, wordBreak: 'break-word' }, title),
			el('div', { display: 'flex', fontSize: 30, color: '#e8f2fd' }, 'Deny by default architecture testing'),
		],
	);
	const svg = await satori(tree as never, { width: OG_WIDTH, height: OG_HEIGHT, fonts: loadFonts() });
	return sharp(Buffer.from(svg)).png().toBuffer();
}
