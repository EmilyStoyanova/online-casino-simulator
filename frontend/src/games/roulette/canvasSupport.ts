/**
 * Whether this browser can draw the wheel at all: the 3D wheel draws its numerals on a 2D canvas, so a
 * 2D context is the minimum (WebGL is checked separately, `roulette3d/webglSupport`; without it the
 * SVG wheel is used). `RouletteWheel` calls it before loading any wheel chunk.
 */
export function canRenderWheel(doc: Document = document): boolean {
  try {
    return Boolean(doc.createElement('canvas').getContext('2d'))
  } catch {
    return false
  }
}
