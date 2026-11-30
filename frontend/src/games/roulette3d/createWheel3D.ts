import {
  BoxGeometry,
  BufferGeometry,
  CanvasTexture,
  CubeTexture,
  CylinderGeometry,
  DirectionalLight,
  DoubleSide,
  Float32BufferAttribute,
  Group,
  HemisphereLight,
  LatheGeometry,
  Matrix4,
  Mesh,
  MeshBasicMaterial,
  MeshPhongMaterial,
  MeshStandardMaterial,
  MixOperation,
  MultiplyOperation,
  NeutralToneMapping,
  OctahedronGeometry,
  PerspectiveCamera,
  PlaneGeometry,
  Scene,
  SphereGeometry,
  SRGBColorSpace,
  TorusGeometry,
  Vector2,
  WebGLRenderer,
  type Material,
  type Texture,
} from 'three'
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js'
import { EUROPEAN_WHEEL_ORDER, numberColor } from '../../features/roulette/rouletteNumbers'
import { parseThemeColors } from '../../theme/themeColors'
import tokensCss from '../../theme/tokens.css?raw'
import type { RouletteNumberColor } from '../../types/roulette'
import type { WheelGame } from '../roulette/createWheelGame'
import { NEUTRAL_ROTATION, pocketIndex, POCKET_ANGLE } from '../roulette/wheelConfig'
import { createWheelGame as createSvgWheel } from './createWheelSvg'
import { BALL_RADII, planSpin, poseAt, restingPose, type SpinPlan, type WheelPose } from './wheel3dMotion'

/**
 * The roulette wheel: a European single-zero wheel in real 3D with imperative Three.js (ADR-0008), behind
 * the same `WheelGame` interface as the Phaser wheel, with the SVG wheel as its fallback. Everything is procedural (no models, no image
 * files); the colours come from `tokens.css`, the reflections from a small panorama drawn in code.
 *
 * - It never decides an outcome: `spinTo` receives the server's number; the motion is `wheel3dMotion`.
 * - Shaders are compiled asynchronously before the first frame (the page shows "Loading the wheel…").
 * - Rendering on demand: one frame after a change (resize, fonts, visibility), frames only while a spin
 *   runs, none while the wheel stands still.
 * - Device pixel ratio capped by the drawing buffer: at most 900 px wide and a ratio of 2 (ADR-0008 said
 *   1.5 / 1.25; at 1.25 the numerals were blurred on a 390 px phone with a ratio of 3, measured in R6a).
 *   No shadow maps, no post-processing.
 * - A hidden tab stops the frames; the spin continues where it was when the tab is shown again.
 * - `destroy` releases geometries, materials, textures, the environment map, the observer, the
 *   listener, the renderer and its WebGL context, and removes the canvas.
 */

const colors = parseThemeColors(tokensCss)
const FULL_TURN = 2 * Math.PI
const POCKETS = EUROPEAN_WHEEL_ORDER.length

/** Wheel geometry (radius 1 = the outer edge of the number ring). */
const R = {
  coneEdge: 0.62,
  pocketsOuter: 0.9,
  numbersOuter: 1.05,
  bowlOuter: 1.44,
} as const
const Y = { pocketFloor: -0.005, rotorTop: 0.03, fretTop: 0.042 } as const
const BALL_SIZE = 0.034

/** The bowl's cross-section (radius, height): ball track up to the gold rim, then the outer wall. */
const BOWL_PROFILE: readonly [number, number][] = [
  [1.05, 0.02],
  [1.1, 0.045],
  [1.17, 0.085],
  [1.24, 0.13],
  [1.29, 0.17],
  [1.31, 0.2],
  [1.315, 0.215],
  [1.37, 0.228],
  [1.42, 0.212],
  [1.44, 0.17],
  [1.44, -0.1],
  [1.4, -0.16],
]

/** Height of the ball track at radius `r` (the inner, sloped part of the profile). */
function trackHeight(r: number): number {
  for (let i = 1; i < 6; i += 1) {
    const [r0, y0] = BOWL_PROFILE[i - 1] as [number, number]
    const [r1, y1] = BOWL_PROFILE[i] as [number, number]
    if (r <= r1) return y0 + ((Math.max(r, r0) - r0) / (r1 - r0)) * (y1 - y0)
  }
  return 0.2
}

/** A point at a clockwise angle from the front (+z, towards the camera), seen from above. */
const polar = (angle: number, radius: number): [number, number] => [-Math.sin(angle) * radius, Math.cos(angle) * radius]

/** A flat annular sector facing up, with `u` running along the angle (left to right seen from outside). */
function sector(from: number, to: number, inner: number, outer: number, y: number, segments: number): BufferGeometry {
  const positions: number[] = []
  const uvs: number[] = []
  const normals: number[] = []
  const index: number[] = []
  for (let s = 0; s <= segments; s += 1) {
    const angle = from + ((to - from) * s) / segments
    const u = 1 - (angle - from) / FULL_TURN
    for (const [radius, v] of [
      [inner, 1],
      [outer, 0],
    ] as const) {
      const [x, z] = polar(angle, radius)
      positions.push(x, y, z)
      uvs.push(u, v)
      normals.push(0, 1, 0)
    }
  }
  for (let s = 0; s < segments; s += 1) {
    const a = s * 2
    // Counter-clockwise seen from above, so the face points up.
    index.push(a, a + 3, a + 1, a, a + 2, a + 3)
  }
  const geometry = new BufferGeometry()
  geometry.setAttribute('position', new Float32BufferAttribute(positions, 3))
  geometry.setAttribute('uv', new Float32BufferAttribute(uvs, 2))
  geometry.setAttribute('normal', new Float32BufferAttribute(normals, 3))
  geometry.setIndex(index)
  return geometry
}

const lathe = (points: readonly [number, number][], segments = 128) =>
  new LatheGeometry(
    points.map(([r, y]) => new Vector2(r, y)),
    segments,
  )

/**
 * The number ring as one texture: a cell per pocket in the wheel's order, in the pocket colour, with the
 * numeral upright when read from outside the wheel and thin gold lines between the cells.
 */
function numberRingTexture(doc: Document, font: string): CanvasTexture {
  const cell = 72
  const canvas = doc.createElement('canvas')
  canvas.width = cell * POCKETS
  canvas.height = 96
  const ctx = canvas.getContext('2d')
  if (!ctx) throw new Error('No 2D canvas for the number ring.')
  const fill: Record<RouletteNumberColor, string> = {
    RED: colors['pocket-red'],
    BLACK: colors['pocket-black'],
    GREEN: colors['pocket-green'],
  }
  EUROPEAN_WHEEL_ORDER.forEach((value, index) => {
    const x = (POCKETS - 1 - index) * cell
    ctx.fillStyle = fill[numberColor(value)]
    ctx.fillRect(x, 0, cell, canvas.height)
    ctx.fillStyle = colors.gold
    ctx.fillRect(x, 0, 2, canvas.height)
    ctx.fillStyle = colors['pocket-numeral']
    ctx.font = `800 46px ${font}`
    ctx.textAlign = 'center'
    ctx.textBaseline = 'middle'
    ctx.fillText(String(value), x + cell / 2, canvas.height * 0.54)
  })
  // Gold edge lines along the inner and outer rim of the ring.
  ctx.fillStyle = colors.gold
  ctx.fillRect(0, 0, canvas.width, 3)
  ctx.fillRect(0, canvas.height - 3, canvas.width, 3)
  const texture = new CanvasTexture(canvas)
  texture.colorSpace = SRGBColorSpace
  return texture
}

/**
 * The reflections: a tiny procedural cube map (six 64 px canvases) in the design system's colours, a
 * small cream highlight above, royal purple walls with a lavender softbox and a navy floor. Phong materials sample it
 * directly, so there is no PMREM pass: its shaders compiled synchronously and blocked the page for
 * 1.4 to 1.6 s on a cold start on an Intel GPU (R6a measurement, `RoomEnvironment` and a panorama).
 */
function environmentCube(doc: Document): CubeTexture {
  const face = (paint: (ctx: CanvasRenderingContext2D) => void) => {
    const canvas = doc.createElement('canvas')
    canvas.width = 64
    canvas.height = 64
    const ctx = canvas.getContext('2d')
    if (ctx) paint(ctx)
    return canvas
  }
  const wall = (softbox: boolean) =>
    face((ctx) => {
      const gradient = ctx.createLinearGradient(0, 0, 0, 64)
      gradient.addColorStop(0, colors.royal)
      gradient.addColorStop(0.5, colors['royal-900'])
      gradient.addColorStop(1, colors['navy-950'])
      ctx.fillStyle = gradient
      ctx.fillRect(0, 0, 64, 64)
      if (softbox) {
        ctx.fillStyle = colors.lavender
        ctx.fillRect(16, 8, 32, 8)
      }
    })
  const top = face((ctx) => {
    const gradient = ctx.createRadialGradient(32, 32, 2, 32, 32, 46)
    gradient.addColorStop(0, colors.cream)
    gradient.addColorStop(0.2, colors.lavender)
    gradient.addColorStop(0.55, colors.royal)
    gradient.addColorStop(1, colors['royal-900'])
    ctx.fillStyle = gradient
    ctx.fillRect(0, 0, 64, 64)
  })
  const floor = face((ctx) => {
    ctx.fillStyle = colors['navy-950']
    ctx.fillRect(0, 0, 64, 64)
  })
  const cube = new CubeTexture([wall(true), wall(false), top, floor, wall(false), wall(true)])
  cube.colorSpace = SRGBColorSpace
  cube.needsUpdate = true
  return cube
}

/** A soft round shadow under the wheel (128 px gradient; no shadow maps). */
function contactShadowTexture(doc: Document): CanvasTexture {
  const canvas = doc.createElement('canvas')
  canvas.width = 128
  canvas.height = 128
  const ctx = canvas.getContext('2d')
  if (ctx) {
    const gradient = ctx.createRadialGradient(64, 64, 20, 64, 64, 64)
    gradient.addColorStop(0, 'rgba(0,0,0,0.6)')
    gradient.addColorStop(1, 'rgba(0,0,0,0)')
    ctx.fillStyle = gradient
    ctx.fillRect(0, 0, 128, 128)
  }
  return new CanvasTexture(canvas)
}

/** Gold: lit colour multiplied by the reflection (Phong, no PMREM), with a warm highlight. */
const goldMaterial = (envMap: CubeTexture, color: string, shininess: number) =>
  new MeshPhongMaterial({ color, specular: colors.cream, shininess, envMap, combine: MultiplyOperation, reflectivity: 0.55 })
/** Lacquer: its colour with a soft mirrored sheen of the environment. */
const lacquerMaterial = (envMap: CubeTexture, color: string, reflectivity: number) =>
  new MeshPhongMaterial({ color, specular: colors.lavender, shininess: 70, envMap, combine: MixOperation, reflectivity, side: DoubleSide })

interface Built {
  scene: Scene
  rotor: Group
  ball: Mesh
  textures: Texture[]
  setNumberTexture: (texture: CanvasTexture) => void
}

function buildScene(doc: Document): Built {
  const scene = new Scene()
  const environment = environmentCube(doc)
  const textures: Texture[] = [environment]

  const gold = goldMaterial(environment, colors.gold, 60)
  const brightGold = goldMaterial(environment, colors['gold-soft'], 90)
  const lacquer = lacquerMaterial(environment, colors['royal-900'], 0.07)
  const track = lacquerMaterial(environment, colors['navy-800'], 0.09)
  const cone = lacquerMaterial(environment, colors.royal, 0.09)
  const pocket: Record<RouletteNumberColor, MeshStandardMaterial> = {
    RED: new MeshStandardMaterial({ color: colors['pocket-red'], roughness: 0.55 }),
    BLACK: new MeshStandardMaterial({ color: colors['pocket-black'], roughness: 0.5 }),
    GREEN: new MeshStandardMaterial({ color: colors['pocket-green'], roughness: 0.55 }),
  }

  // Static bowl: lacquered outer body, the ball track (the inner slope) and the gold rim.
  const bowl = new Group()
  bowl.add(new Mesh(lathe(BOWL_PROFILE.slice(5)), lacquer))
  bowl.add(new Mesh(lathe(BOWL_PROFILE.slice(0, 7)), track))
  const rim = new Mesh(new TorusGeometry(1.372, 0.024, 16, 160), gold)
  rim.rotation.x = Math.PI / 2
  rim.position.y = 0.228
  bowl.add(rim)
  const innerRim = new Mesh(new TorusGeometry(1.05, 0.008, 8, 160), gold)
  innerRim.rotation.x = Math.PI / 2
  innerRim.position.y = 0.022
  bowl.add(innerRim)
  // Eight gold deflectors on the track (decorative; the ball's path never touches them).
  const deflector = new OctahedronGeometry(0.03)
  deflector.scale(0.8, 0.45, 1.8)
  for (let i = 0; i < 8; i += 1) {
    const angle = (i + 0.5) * (FULL_TURN / 8)
    const mesh = new Mesh(deflector, brightGold)
    const [x, z] = polar(angle, 1.25)
    mesh.position.set(x, trackHeight(1.25) + 0.012, z)
    mesh.rotation.y = -angle
    bowl.add(mesh)
  }
  scene.add(bowl)

  // Rotor: pockets, frets, number ring, cone and turret; it turns as one group.
  const rotor = new Group()
  const byColor: Record<RouletteNumberColor, BufferGeometry[]> = { RED: [], BLACK: [], GREEN: [] }
  const frets: BufferGeometry[] = []
  EUROPEAN_WHEEL_ORDER.forEach((value, index) => {
    const centre = index * POCKET_ANGLE
    byColor[numberColor(value)].push(sector(centre - POCKET_ANGLE / 2, centre + POCKET_ANGLE / 2, R.coneEdge, R.pocketsOuter, Y.pocketFloor, 3))
    const edge = centre + POCKET_ANGLE / 2
    const fret = new BoxGeometry(0.009, Y.fretTop - Y.pocketFloor, R.pocketsOuter - R.coneEdge)
    const [x, z] = polar(edge, (R.pocketsOuter + R.coneEdge) / 2)
    fret.applyMatrix4(new Matrix4().makeRotationY(-edge).setPosition(x, (Y.fretTop + Y.pocketFloor) / 2, z))
    frets.push(fret)
  })
  for (const color of ['RED', 'BLACK', 'GREEN'] as const) {
    const merged = mergeGeometries(byColor[color])
    byColor[color].forEach((geometry) => geometry.dispose())
    if (merged) rotor.add(new Mesh(merged, pocket[color]))
  }
  const mergedFrets = mergeGeometries(frets)
  frets.forEach((geometry) => geometry.dispose())
  if (mergedFrets) rotor.add(new Mesh(mergedFrets, brightGold))
  // Pocket walls: the gold ring around the pockets and the rotor's dark body below the number ring.
  rotor.add(new Mesh(new CylinderGeometry(R.pocketsOuter, R.pocketsOuter, Y.rotorTop - Y.pocketFloor, 128, 1, true), gold).translateY((Y.rotorTop + Y.pocketFloor) / 2))
  rotor.add(new Mesh(new CylinderGeometry(R.numbersOuter, R.numbersOuter * 0.97, 0.15, 128, 1, true), lacquer).translateY(Y.rotorTop - 0.075))

  const numbersMaterial = new MeshStandardMaterial({ roughness: 0.42, metalness: 0.05 })
  rotor.add(new Mesh(sector(-POCKET_ANGLE / 2, FULL_TURN - POCKET_ANGLE / 2, R.pocketsOuter, R.numbersOuter, Y.rotorTop, POCKETS * 4), numbersMaterial))

  rotor.add(
    new Mesh(
      lathe([
        [R.coneEdge + 0.004, Y.pocketFloor],
        [R.coneEdge, 0.045],
        [0.5, 0.088],
        [0.33, 0.14],
        [0.17, 0.166],
        [0, 0.174],
      ]),
      cone,
    ),
  )
  // Turret: a gold spindle with four arms and knobs.
  const turret = new Group()
  turret.add(new Mesh(new CylinderGeometry(0.05, 0.085, 0.12, 48), gold).translateY(0.225))
  turret.add(new Mesh(new SphereGeometry(0.045, 32, 16), brightGold).translateY(0.31))
  const arm = new CylinderGeometry(0.012, 0.012, 0.4, 16)
  arm.rotateZ(Math.PI / 2)
  const knob = new SphereGeometry(0.026, 24, 12)
  for (const turn of [0, Math.PI / 2]) {
    const bar = new Mesh(arm, gold)
    bar.rotation.y = turn
    bar.position.y = 0.245
    turret.add(bar)
    for (const end of [-0.2, 0.2]) {
      const k = new Mesh(knob, brightGold)
      k.position.set(Math.cos(turn) * end, 0.245, -Math.sin(turn) * end)
      turret.add(k)
    }
  }
  rotor.add(turret)
  scene.add(rotor)

  const ball = new Mesh(
    new SphereGeometry(BALL_SIZE, 32, 16),
    new MeshPhongMaterial({ color: colors.cream, specular: 0xffffff, shininess: 120, envMap: environment, combine: MixOperation, reflectivity: 0.12 }),
  )
  ball.visible = false
  scene.add(ball)

  const shadowTexture = contactShadowTexture(doc)
  textures.push(shadowTexture)
  const shadow = new Mesh(new PlaneGeometry(3.3, 3.3), new MeshBasicMaterial({ map: shadowTexture, transparent: true, depthWrite: false }))
  shadow.rotation.x = -Math.PI / 2
  shadow.position.y = -0.17
  scene.add(shadow)

  // Light: the design system's cream key light, a lavender rim from behind, a navy/lavender fill.
  scene.add(new HemisphereLight(colors.lavender, colors['navy-950'], 0.7))
  const key = new DirectionalLight(colors.cream, 2.6)
  key.position.set(2.2, 5, 3.6)
  scene.add(key)
  const rimLight = new DirectionalLight(colors.lavender, 1.1)
  rimLight.position.set(-4, 2.4, -3.5)
  scene.add(rimLight)

  return {
    scene,
    rotor,
    ball,
    textures,
    setNumberTexture: (texture) => {
      numbersMaterial.map?.dispose()
      numbersMaterial.map = texture
      numbersMaterial.needsUpdate = true
    },
  }
}

/** Frees every geometry, material and texture reachable from the scene. */
function disposeScene(scene: Scene): void {
  const geometries = new Set<BufferGeometry>()
  const materials = new Set<Material>()
  scene.traverse((object) => {
    if (object instanceof Mesh) {
      geometries.add(object.geometry as BufferGeometry)
      for (const material of Array.isArray(object.material) ? object.material : [object.material]) materials.add(material as Material)
    }
  })
  geometries.forEach((geometry) => geometry.dispose())
  materials.forEach((material) => {
    for (const value of Object.values(material)) if (value && (value as Texture).isTexture) (value as Texture).dispose()
    material.dispose()
  })
}

/** The drawing buffer's width limit in device pixels (keeps the GPU cost of phones near that of desktops). */
const MAX_BUFFER_WIDTH = 900
const FONT = '"Manrope Variable", ui-sans-serif, system-ui, sans-serif'
/** How long the numerals wait for the self-hosted font before using the fallback. */
const FONT_WAIT_MS = 700

/**
 * The Three.js wheel inside `parent`. Throws when it cannot start (after releasing whatever it had
 * created); calls `onContextLost` when the browser takes its WebGL context away.
 */
function createThreeWheel(parent: HTMLElement, { reducedMotion }: { reducedMotion: boolean }, onContextLost: () => void): WheelGame {
  performance.mark('wheel3d:create')

  const renderer = new WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'default' })
  try {
    return startThreeWheel(parent, renderer, reducedMotion, onContextLost)
  } catch (error) {
    renderer.dispose()
    renderer.forceContextLoss()
    renderer.domElement.remove()
    throw error
  }
}

function startThreeWheel(parent: HTMLElement, renderer: WebGLRenderer, reducedMotion: boolean, onContextLost: () => void): WheelGame {
  const doc = parent.ownerDocument
  const win = doc.defaultView ?? window
  renderer.toneMapping = NeutralToneMapping
  renderer.toneMappingExposure = 1.05
  renderer.outputColorSpace = SRGBColorSpace
  const canvas = renderer.domElement
  canvas.className = 'pointer-events-none absolute inset-0 size-full'
  canvas.setAttribute('aria-hidden', 'true')
  parent.appendChild(canvas)
  performance.mark('wheel3d:renderer')

  const { scene, rotor, ball, textures, setNumberTexture } = buildScene(doc)
  performance.mark('wheel3d:scene')
  performance.mark('wheel3d:environment')
  // A first number texture, so the shaders are compiled with it; redrawn once the font is loaded.
  setNumberTexture(numberRingTexture(doc, FONT))

  const camera = new PerspectiveCamera(30, 1, 0.1, 40)

  let rotation = NEUTRAL_ROTATION
  let reduced = reducedMotion
  let destroyed = false
  /** No frame before the shaders are compiled: a render would compile them synchronously. */
  let compiled = false
  let frame = 0
  let hiddenAt: number | null = null
  let spin: { plan: SpinPlan; start: number | null; resolve: () => void } | null = null

  const applyPose = (pose: WheelPose) => {
    rotation = pose.rotation
    rotor.rotation.y = -pose.rotation
    const [x, z] = polar(pose.ballAngle, pose.ballRadius)
    const inPocket = Y.pocketFloor + BALL_SIZE
    const onTrack = trackHeight(BALL_RADII.track) + BALL_SIZE
    ball.position.set(x, inPocket + (onTrack - inPocket) * pose.ballLift ** 0.7, z)
    ball.visible = true
  }
  rotor.rotation.y = -rotation

  const resize = () => {
    const width = Math.max(1, parent.clientWidth)
    const height = Math.max(1, parent.clientHeight)
    renderer.setPixelRatio(Math.min(win.devicePixelRatio || 1, 2, MAX_BUFFER_WIDTH / width))
    renderer.setSize(width, height, false)
    camera.aspect = width / height
    // Fit the whole bowl at a 55° view from above, whatever the aspect ratio.
    const vertical = Math.tan((camera.fov * Math.PI) / 360)
    const distance = Math.max(1.56 / (vertical * camera.aspect), 1.5 / vertical)
    const elevation = (55 * Math.PI) / 180
    camera.position.set(0, Math.sin(elevation) * distance, Math.cos(elevation) * distance)
    camera.lookAt(0, -0.05, 0.08)
    camera.updateProjectionMatrix()
  }

  const finishSpin = () => {
    const running = spin
    spin = null
    running?.resolve()
  }

  const tick = (now: number) => {
    frame = 0
    if (destroyed) return
    if (spin) {
      spin.start ??= now
      const pose = poseAt(spin.plan, now - spin.start)
      applyPose(pose)
      if (pose.done) finishSpin()
    }
    renderer.render(scene, camera)
    if (spin) requestRender()
  }
  function requestRender() {
    if (frame !== 0 || destroyed || !compiled || doc.hidden) return
    frame = win.requestAnimationFrame(tick)
  }

  const onVisibility = () => {
    if (doc.hidden) {
      if (frame !== 0) win.cancelAnimationFrame(frame)
      frame = 0
      hiddenAt = performance.now()
    } else {
      // Continue the spin where it stopped instead of jumping ahead.
      if (spin?.start != null && hiddenAt !== null) spin.start += performance.now() - hiddenAt
      hiddenAt = null
      requestRender()
    }
  }
  doc.addEventListener('visibilitychange', onVisibility)
  // Lost by the browser (GPU reset, too many contexts, …): the caller switches to the SVG wheel.
  const onLost = () => {
    if (!destroyed) queueMicrotask(onContextLost)
  }
  canvas.addEventListener('webglcontextlost', onLost)
  const observer = new ResizeObserver(() => {
    resize()
    requestRender()
  })
  observer.observe(parent)

  let markGone: () => void = () => undefined
  const gone = new Promise<void>((resolve) => {
    markGone = resolve
  })
  const fontsReady = doc.fonts
    ? Promise.race([doc.fonts.load(`800 46px ${FONT}`), new Promise((resolve) => win.setTimeout(resolve, FONT_WAIT_MS))])
    : Promise.resolve()
  // Shaders compile without blocking the page where the browser can (KHR_parallel_shader_compile).
  // The ball is visible meanwhile, so its material is compiled too and the first spin has no hitch.
  resize()
  ball.visible = true
  const shadersReady = renderer
    .compileAsync(scene, camera)
    .catch(() => undefined)
    .then(() => performance.measure('wheel3d:compile', 'wheel3d:environment'))
  const ready = Promise.all([fontsReady.catch(() => undefined), shadersReady]).then(() => {
    if (destroyed) return gone
    ball.visible = false
    compiled = true
    setNumberTexture(numberRingTexture(doc, FONT))
    renderer.render(scene, camera)
    performance.measure('wheel3d:first-frame', 'wheel3d:create')
    return undefined
  })

  const notShown = () => new Error('The wheel is not shown.')
  return {
    ready,
    spinTo: async (winningNumber) => {
      pocketIndex(winningNumber) // RangeError for anything but 0–36
      if (destroyed) throw notShown()
      await Promise.race([ready, gone])
      if (destroyed) throw notShown()
      finishSpin()
      if (reduced) {
        applyPose(restingPose(winningNumber))
        requestRender()
        return
      }
      await new Promise<void>((resolve) => {
        spin = { plan: planSpin(rotation, winningNumber), start: null, resolve }
        requestRender()
      })
    },
    setReducedMotion: (value) => {
      if (destroyed) return
      reduced = value
      // A running spin ends at once in its final pose when reduced motion is switched on.
      if (value && spin) {
        applyPose(restingPose(spin.plan.winningNumber))
        finishSpin()
        requestRender()
      }
    },
    destroy: () => {
      if (destroyed) return
      destroyed = true
      if (frame !== 0) win.cancelAnimationFrame(frame)
      frame = 0
      finishSpin()
      markGone()
      observer.disconnect()
      doc.removeEventListener('visibilitychange', onVisibility)
      canvas.removeEventListener('webglcontextlost', onLost)
      disposeScene(scene)
      textures.forEach((texture) => texture.dispose())
      renderer.dispose()
      renderer.forceContextLoss()
      canvas.remove()
    },
  }
}

/**
 * The roulette wheel (ADR-0008): the Three.js wheel, or the still SVG wheel when the 3D one cannot start
 * or loses its WebGL context later. Only the picture changes: the wheel never sends a request, so a
 * fallback can neither repeat a bet nor change a balance, and it always shows the server's number.
 *
 * - The renderer cannot start (no context, a failing shader, no 2D canvas for the numerals): the SVG
 *   wheel at once.
 * - The context is lost while the wheel waits: the SVG wheel in its neutral position.
 * - The context is lost during a spin: the spin ends, and the SVG wheel shows the server's number with
 *   the ball in its pocket before `spinTo` resolves.
 */
export function createWheelGame(parent: HTMLElement, options: { reducedMotion: boolean }): WheelGame {
  let destroyed = false
  let svg: WheelGame | null = null
  let three: WheelGame | null = null
  let markReady: () => void = () => undefined
  const ready = new Promise<void>((resolve) => {
    markReady = resolve
  })
  let markGone: () => void = () => undefined
  const gone = new Promise<void>((resolve) => {
    markGone = resolve
  })

  const toSvg = () => {
    if (destroyed || svg) return
    svg = createSvgWheel(parent)
    markReady()
    // Ends a running 3D spin (its promise resolves); `spinTo` below then shows the number on the SVG.
    three?.destroy()
  }

  try {
    three = createThreeWheel(parent, options, toSvg)
    void three.ready.then(markReady)
  } catch {
    three = null
    toSvg()
  }

  const notShown = () => new Error('The wheel is not shown.')
  return {
    ready,
    spinTo: async (winningNumber) => {
      pocketIndex(winningNumber) // RangeError for anything but 0–36
      if (destroyed) throw notShown()
      await Promise.race([ready, gone])
      if (destroyed) throw notShown()
      if (!svg && three) await three.spinTo(winningNumber).catch(() => undefined)
      if (destroyed) throw notShown()
      if (svg) await svg.spinTo(winningNumber)
    },
    setReducedMotion: (value) => {
      if (destroyed) return
      ;(svg ?? three)?.setReducedMotion(value)
    },
    destroy: () => {
      if (destroyed) return
      destroyed = true
      markGone()
      three?.destroy()
      svg?.destroy()
    },
  }
}
