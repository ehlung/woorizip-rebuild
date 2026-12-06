/**
 * WCAG 2.2의 상대 휘도와 대비 계산(https://www.w3.org/TR/WCAG22/#dfn-contrast-ratio). 토큰 테스트가 대비 기준을
 * 확인하는 데 쓴다(A-73).
 */
type Rgba = { r: number; g: number; b: number; a: number };

export function parseColor(value: string): Rgba {
  const hex = /^#([0-9a-f]{6})$/i.exec(value);
  if (hex) {
    const n = parseInt(hex[1], 16);
    return { r: (n >> 16) & 255, g: (n >> 8) & 255, b: n & 255, a: 1 };
  }
  const rgba = /^rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*(?:,\s*([\d.]+)\s*)?\)$/i.exec(value);
  if (rgba) {
    return { r: Number(rgba[1]), g: Number(rgba[2]), b: Number(rgba[3]), a: rgba[4] === undefined ? 1 : Number(rgba[4]) };
  }
  throw new Error(`색상 값을 읽을 수 없습니다: ${value}`);
}

/** 반투명 색을 불투명한 바탕 위에 겹친 색 */
function composite(top: Rgba, bottom: Rgba): Rgba {
  const mix = (t: number, b: number) => t * top.a + b * (1 - top.a);
  return { r: mix(top.r, bottom.r), g: mix(top.g, bottom.g), b: mix(top.b, bottom.b), a: 1 };
}

function luminance({ r, g, b }: Rgba): number {
  const channel = (c: number) => {
    const s = c / 255;
    return s <= 0.04045 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
  };
  return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b);
}

/** 글자색과 배경색의 대비. 배경이 반투명이면 backdrop 위에 겹친 색으로 잰다. */
export function contrastRatio(text: string, background: string, backdrop?: string): number {
  let bg = parseColor(background);
  if (bg.a < 1) {
    if (backdrop === undefined) {
      throw new Error(`반투명 배경(${background})은 아래에 깔리는 색이 있어야 대비를 잴 수 있습니다.`);
    }
    bg = composite(bg, parseColor(backdrop));
  }
  const fg = composite(parseColor(text), bg);
  const [light, dark] = [luminance(fg), luminance(bg)].sort((a, b) => b - a);
  return (light + 0.05) / (dark + 0.05);
}
