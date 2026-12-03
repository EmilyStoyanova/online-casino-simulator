# ADR-0008: Three.js roulette renderer with an SVG fallback (conditional)

- **Status:** Accepted (2026-11-30). Three.js is the only roulette renderer; Phaser was removed in R6d.
  - **History:** proposed and direction approved on 2026-11-26; on 2026-11-30 the owner approved the R6a prototype, a conditional "go", and the amendments below (Phong materials, procedural reflections, revised pixel ratio limit, on-demand rendering).
  - **R6c** (Three.js by default, SVG fallback on initialisation failure and context loss) was approved on 2026-11-30.
  - **R6d** removed Phaser: the dependency (and `eventemitter3`), `RouletteScene`, `createWheelGame`, their tests and the `VITE_WHEEL_RENDERER` switch.
- **Date:** 2026-11-26; amended 2026-11-30 (R6a results)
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
   - a device pixel ratio limited by the drawing buffer: at most 900 px wide and a ratio of 2 (amended
     2026-11-30; see below);
   - no shadow maps;
   - a paused loop while the tab is hidden;
   - full disposal on leave: geometries, materials, textures, renderer and WebGL context.
7. **Materials and reflections (amended 2026-11-30):** Phong materials (`MeshPhongMaterial`) for the
   gold, the lacquer and the ball, with a procedural cube map (six 64 px canvases in the token colours)
   as their reflection; `MeshStandardMaterial` without an environment for the pockets and the number
   ring. **No PMREM** (`scene.environment`, `RoomEnvironment`, `fromEquirectangular`): its shaders
   compile synchronously. Other shaders are compiled with `compileAsync` before the first frame.
8. **Spin duration:** the same as the Phaser wheel's (`SPIN_DURATION_MS`, 4.5 s) for every outcome, so
   the page's reveal limit (`REVEAL_LIMIT_MS` = duration + 3 s) still covers loading and the whole spin.
9. **Renderer selection:** Three.js only (R6d removed the build-time switch used during the migration);
   the loader requests the Three.js chunk with WebGL and only the SVG chunk without it.
10. **Fallback after the start (R6c):** a renderer that cannot start, or a lost WebGL context, falls back
   to the SVG wheel; a spin in progress ends on it with the server's number. The wheel never sends a
   request, so a fallback cannot repeat a bet or change the wallet.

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

## R6a results (2026-11-30)

Measured in real Chrome on an Intel Iris Plus GPU (ANGLE, Direct3D 11), on an isolated stack, with
production builds under the Vercel CSP. "Phone" means phone emulation (390 × 844, ratio 3) with 4× CPU
throttling: Chrome throttles the CPU only, not the GPU.

| Criterion | Result | Met |
|---|---|---|
| Correctness | Ball in the server's pocket for all 37 numbers from five start angles (unit test); launched only after the answer; same launch point and duration for every number | yes |
| Chunk size | **140.44 kB gzip** against Phaser's 358.89 kB (−61 %) | yes |
| Idle cost | **0** `requestAnimationFrame` calls per 2 s while idle (Phaser: 121 on desktop, 91 on the phone) | yes |
| Spin frames | Desktop 59.9 fps, p95 16.8 ms. Phone 53.3 fps, p95 33.4 ms, 4 frames > 50 ms (Phaser: 47.2 fps, p95 49.9 ms, 7) | yes |
| First frame | 336 ms desktop (cold browser), 972 ms phone; longest main-thread task 118 ms and 256 ms | yes |
| Lifecycle | Resize; hidden document (simulated: 0 frames while hidden, the spin resumes where it stopped); 10 mount/unmount cycles: 0 canvases, **0 live WebGL contexts** of 11, no extra visibility listener, heap 15.9 MB (Phaser after 3 cycles: 4 live contexts of 4, 22.7 MB) | yes; StrictMode in a real browser is checked in R6c |
| CSP | 0 violations (3D, SVG fallback and Phaser) | yes |
| Fallback | `--disable-webgl`: the SVG wheel; only its 0.97 kB chunk is requested | yes |

**Deviations from the decision as first written:**
- **No PMREM:** the first prototype used `RoomEnvironment` through PMREM and blocked the page for 1.6–1.9 s on a cold start; a PMREM panorama still took 1.4 s. Its shaders compile synchronously. Hence Phong materials with a procedural cube map (decision 7).
- **Pixel ratio:** ADR's cap of 1.25 on small screens blurred the numerals on a 390 px phone with a ratio of 3. The drawing-buffer limit (900 px, ratio ≤ 2) keeps the phone's cost near the desktop's.
- **Spin duration:** 4.5 s, as with Phaser, instead of the prototype's first 5.2 s, which together with loading could exceed the reveal limit.
- **While the request is pending,** the wheel stands still (allowed but not required by decision 3), so nothing animates continuously.

**Known limitations:**
- Phong is not physically based: the gold is convincing but simpler than a PBR metal.
- The numerals on the far side of the wheel are upside down and small, as on a real wheel.
- `@types/three` (development only) brings type-only packages, among them `@dimforge/rapier3d-compat`; none is imported or bundled.
- **Not measured:** physical phones (deferred by the owner; pending) and GPU throttling.
- **Context loss and initialisation failures:** a lost WebGL context and a failure to initialise the renderer fall back to the SVG wheel; implemented and checked in R6c.
- **Bundle:** the Three.js chunk (558.66 kB raw) is above Vite's 500 kB warning limit; it is lazy and only loaded on the roulette page. The chunk budget belongs to R7.

## Consequences

- ✅ A genuine 3D wheel with a smaller, idle-free renderer, if the prototype confirms the estimates.
- ✅ The scene redesign is independent of the renderer and is delivered first (R6b).
- ✅ Done in R6d: the dependency swap (`phaser` → `three`); the Phaser lifecycle fixes
  (`WheelPhaserGame`) and their tests were removed with it, and the behaviour they covered (validation,
  destroy, reduced motion, cleanup) is tested on the Three.js wheel (`createWheel3D.lifecycle.test.ts`).
- ✅ `architecture.md` §4.6 and the README describe the Three.js wheel.
