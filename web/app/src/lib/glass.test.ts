import { describe, expect, it } from 'vitest';
import { glassEnabled } from './glass';

const base = { reducedTransparency: false, moreContrast: false, backdropSupported: true, userEnabled: true };

describe('glassEnabled', () => {
  it('is on by default where the browser supports backdrop-filter', () => {
    expect(glassEnabled(base)).toBe(true);
  });

  it.each([
    ['reduced transparency', { reducedTransparency: true }],
    ['increased contrast', { moreContrast: true }],
    ['no backdrop-filter', { backdropSupported: false }],
    ['user switched it off', { userEnabled: false }],
  ])('falls back to opaque for %s', (_label, change) => {
    expect(glassEnabled({ ...base, ...change })).toBe(false);
  });
});
