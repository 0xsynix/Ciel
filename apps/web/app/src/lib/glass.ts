/**
 * Web side of the Liquid Glass material: one `data-glass="off"` switch on <html>
 * that makes every glass surface opaque (see styles/tokens.css). The system wins:
 * reduced transparency, increased contrast, or a browser without backdrop-filter
 * turns glass off whatever the user chose.
 */
export interface GlassEnvironment {
  reducedTransparency: boolean;
  moreContrast: boolean;
  backdropSupported: boolean;
  userEnabled: boolean;
}

export const glassEnabled = (env: GlassEnvironment): boolean =>
  env.userEnabled && env.backdropSupported && !env.reducedTransparency && !env.moreContrast;

/** Sets the switch now and keeps it in step with the system preferences. Returns a cleanup. */
export function applyGlassMode(userEnabled = true, root: HTMLElement = document.documentElement): () => void {
  const transparency = matchMedia('(prefers-reduced-transparency: reduce)');
  const contrast = matchMedia('(prefers-contrast: more)');
  const backdropSupported =
    typeof CSS !== 'undefined' &&
    (CSS.supports('backdrop-filter', 'blur(1px)') || CSS.supports('-webkit-backdrop-filter', 'blur(1px)'));
  const update = () => {
    const on = glassEnabled({
      reducedTransparency: transparency.matches,
      moreContrast: contrast.matches,
      backdropSupported,
      userEnabled,
    });
    root.dataset.glass = on ? 'on' : 'off';
  };
  update();
  transparency.addEventListener('change', update);
  contrast.addEventListener('change', update);
  return () => {
    transparency.removeEventListener('change', update);
    contrast.removeEventListener('change', update);
  };
}
