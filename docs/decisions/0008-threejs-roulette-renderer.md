# ADR-0008: Three.js roulette renderer with an SVG fallback (conditional)

- **Status:** Proposed (2026-11-26). The direction was approved by the owner on 2026-11-26. Adoption is
  **conditional**: Three.js replaces Phaser only after the R6a prototype meets the criteria below and
  the integrated renderer (R6c) is implemented, tested and approved. Until then Phaser stays.
- **Date:** 2026-11-26
- **Amends:**
  - Week 5 decision Q13 (Phaser for the roulette wheel);
  - implementation plan v1.1 §2 ("Game visualisation: Phaser"), for roulette;
  - [ADR-0007](0007-visual-design-system.md) decision 5 ("Phaser remains the only animation engine").
- **Details:** [`docs/plans/visual-redesign.md`](../plans/visual-redesign.md) §11

## Context

The owner wants a scene-based, more game-like roulette:
- betting, then a confirmation dialog;
- a dedicated spin scene with a genuine 3D wheel and ball;
- a result scene;
- the unresolved state kept.

The current wheel is a flat 2D Phaser drawing. Phaser 4.2.1 is a 359 kB gzip lazy chunk, and the
2026-11-26 baseline measured it rendering 60 frames per second while the wheel stands still (about
11–14 % of one core).

Options compared (plan §11):

| Option | Assessment |
|---|---|
| A. Keep Phaser | Flat 2D; renders continuously at idle |
| B. Three.js with React Three Fiber (and Drei) | A second React reconciler. `@react-three/fiber` 9.8.2 declares the peer range `react >=19 <19.4`, coupling every React upgrade to its releases. Drei adds 21 dependencies. Little benefit for one fixed scene |
| **C. Imperative Three.js with an SVG fallback** | One graphics engine behind the existing `WheelGame` interface (`ready`, `spinTo`, `setReducedMotion`, `destroy`). React keeps owning all state and requests |

## Decision

1. **Renderer: imperative `three`** (0.187.0, MIT, no dependencies; `@types/three` 0.187.0 as a
   development dependency) behind the existing `WheelGame` interface.
   - No React Three Fiber.
   - No Drei.
   - No physics engine.
2. **Geometry: procedural, in code.** Bowl, cone, 37 pockets, separators, ball. Numbers on one
   `CanvasTexture`; colours from `tokens.css`.
   - No GLB or glTF models and no external textures for the MVP.
   - No Blender.
   - No Draco, Meshopt or KTX2: they need WebAssembly and `blob:` workers that the CSP does not allow.
3. **Never decides an outcome.** The ball and the wheel are animated deterministically, so the ball
   rests in the pocket of the server's `winningNumber`.
   - The ball is launched only after the server's `200`.
   - While the request is pending, the wheel may turn without a ball.
   - No bounce across neighbouring pockets (no near-miss effect), no slow-down for drama, no camera
     zoom on wins, and the same duration for every outcome.
   - Reduced motion: a still wheel with the ball placed in the pocket.
4. **One engine per session.** Once Three.js is adopted, Phaser is removed: the dependency, the files
   and the tests. Both are never loaded in the same game session.
   - **Until adoption, Phaser stays unchanged.**
   - The R6a prototype runs only in its own branch or behind a development-only switch, never next to
     Phaser in a user session.
5. **Fallback without WebGL:** a static SVG wheel and the HTML result. Not a second engine.
6. **Performance contract:**
   - a separate lazy chunk, prefetched on "Review bets";
   - rendering on demand only (0 animation frames while idle);
   - device pixel ratio capped at 1.5 (1.25 on small screens);
   - no shadow maps;
   - a paused loop while the tab is hidden;
   - full disposal on leave: geometries, materials, textures, renderer and WebGL context.

## Adoption criteria (R6a prototype, measured and recorded)

- **Correctness:** the ball rests in the pocket of every number 0–36 (unit test) and never earlier than
  the server's answer.
- **Chunk size:** the Three.js chunk (gzip) is smaller than the Phaser chunk (358.89 kB gzip).
- **Idle cost:** 0 `requestAnimationFrame` calls while the wheel stands still. Spin frames stay smooth
  with 4× CPU throttling in Chrome DevTools (recorded manually).
- **Lifecycle:** spin, resize, hidden tab, leaving during a spin, StrictMode remount. No leaked WebGL
  context after ten mount/unmount cycles.
- **CSP:** no violation on a production build under the Vercel CSP.
- **Fallback:** without WebGL the SVG fallback and the HTML result are shown.

If a criterion is missed, Phaser stays (option A) and the scene redesign (R6b) is kept, because it does
not depend on the renderer.

## Consequences

- ✅ A genuine 3D wheel with a smaller, idle-free renderer, if the prototype confirms the estimates.
- ✅ The scene redesign is independent of the renderer and is delivered first (R6b).
- ⚠️ A dependency swap (`phaser` → `three`) and the rewrite of the renderer and its tests. The
  Phaser lifecycle fixes (`WheelPhaserGame`) are no longer needed afterwards.
- ⚠️ The architecture documentation (`architecture.md` §4.6, README) changes only when Three.js is
  adopted.
