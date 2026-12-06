import {
  color,
  contrastPairs,
  contrastRatio,
  fontSizeFloor,
  screenSizes,
  sizeTokens,
  touchTargetMinimum,
} from '..';

/** 토큰 값이 ADR 0015의 접근성 기준을 지키는지 (04-evaluation A-73, A-74). */
describe('디자인 토큰', () => {
  test.each(contrastPairs.map((pair) => [pair.where, pair]))(
    'A-73 %s의 대비가 기준을 넘는다',
    (_where, pair) => {
      expect(contrastRatio(pair.text, pair.background, pair.backdrop)).toBeGreaterThanOrEqual(pair.minimum);
    },
  );

  test('글자색 토큰은 모두 대비를 확인하는 조합에 들어 있다', () => {
    const checked = new Set(contrastPairs.map((pair) => pair.text));
    expect(Object.values(color.text).filter((text) => !checked.has(text))).toEqual([]);
  });

  test.each(screenSizes.map((step) => [step]))('A-74 %s 단계의 터치 영역은 48 이상이고 단추는 터치 영역보다 작지 않다', (step) => {
    const { control } = sizeTokens[step];
    expect(control.touch).toBeGreaterThanOrEqual(touchTargetMinimum);
    expect(control.button).toBeGreaterThanOrEqual(control.touch);
    expect(control.avatar).toBeGreaterThanOrEqual(touchTargetMinimum);
    expect(control.record).toBeGreaterThanOrEqual(touchTargetMinimum);
  });

  test.each(screenSizes.map((step) => [step]))('A-74 %s 단계의 글자는 모두 하한 이상이고 줄 간격은 글자보다 크다', (step) => {
    const { font, lineHeight } = sizeTokens[step];
    for (const name of Object.keys(font) as (keyof typeof font)[]) {
      expect(font[name]).toBeGreaterThanOrEqual(fontSizeFloor);
      expect(lineHeight[name]).toBeGreaterThan(font[name]);
    }
  });

  test('단계가 커지면 글자, 간격, 단추, 터치 영역, 아이콘이 모두 함께 커진다', () => {
    const [small, medium, large] = screenSizes.map((step) => sizeTokens[step]);
    for (const group of ['font', 'lineHeight', 'space', 'control'] as const) {
      for (const name of Object.keys(small[group]) as (keyof (typeof small)[typeof group])[]) {
        const values = [small, medium, large].map((tokens) => (tokens[group] as Record<string, number>)[name as string]);
        expect({ group, name, values }).toEqual({ group, name, values: [...values].sort((a, b) => a - b) });
        expect(values[0]).toBeLessThan(values[2]);
      }
    }
  });

  test('반투명 배경은 아래에 깔리는 색 없이는 대비를 재지 않는다', () => {
    expect(() => contrastRatio(color.text.inverse, color.overlay.scrim)).toThrow();
  });
});
