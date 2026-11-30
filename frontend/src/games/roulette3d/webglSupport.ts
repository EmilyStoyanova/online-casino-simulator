/**
 * Whether this browser can create a WebGL context (R6a prototype). Checked before the Three.js chunk is
 * requested, so a browser without WebGL downloads only the small SVG fallback. The test context is
 * released at once (`WEBGL_lose_context`), so it does not count against the browser's context limit.
 * This module does not import Three.js.
 */
export function hasWebGL(doc: Document = document): boolean {
  try {
    const canvas = doc.createElement('canvas')
    const gl = canvas.getContext('webgl2') ?? canvas.getContext('webgl')
    if (!gl) return false
    gl.getExtension('WEBGL_lose_context')?.loseContext()
    return true
  } catch {
    return false
  }
}
