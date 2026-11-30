import { EUROPEAN_WHEEL_ORDER, numberColor } from '../../features/roulette/rouletteNumbers'
import type { RouletteNumberColor } from '../../types/roulette'
import type { WheelGame } from '../roulette/createWheelGame'
import { NEUTRAL_ROTATION, POCKET_ANGLE, restingRotation } from '../roulette/wheelConfig'

/**
 * The fallback of the R6a prototype when the browser has no WebGL (ADR-0008): a still SVG wheel in the
 * same orientation as the 3D one (the result's pocket at the front, the bottom), and the ball placed in
 * it. No engine, no animation: `spinTo` sets the final position at once. Colours are token classes and
 * the rotation is the `transform` attribute, so nothing needs an inline style (CSP `style-src 'self'`).
 */

const SVG = 'http://www.w3.org/2000/svg'
const fill: Record<RouletteNumberColor, string> = { RED: 'fill-pocket-red', BLACK: 'fill-pocket-black', GREEN: 'fill-pocket-green' }
const degrees = (radians: number) => (radians * 180) / Math.PI
/** Clockwise from the bottom (the front), in SVG coordinates (y points down). */
const polar = (angle: number, radius: number) => [-Math.sin(angle) * radius, Math.cos(angle) * radius] as const

function element(doc: Document, name: string, attributes: Record<string, string | number>): SVGElement {
  const node = doc.createElementNS(SVG, name)
  for (const [key, value] of Object.entries(attributes)) node.setAttribute(key, String(value))
  return node
}

function sectorPath(from: number, to: number, inner: number, outer: number): string {
  const [x0, y0] = polar(from, outer)
  const [x1, y1] = polar(to, outer)
  const [x2, y2] = polar(to, inner)
  const [x3, y3] = polar(from, inner)
  return `M${x0} ${y0}A${outer} ${outer} 0 0 1 ${x1} ${y1}L${x2} ${y2}A${inner} ${inner} 0 0 0 ${x3} ${y3}Z`
}

/** No options: a still wheel has no motion to reduce (callers may pass them; they are ignored). */
export function createWheelGame(parent: HTMLElement): WheelGame {
  const doc = parent.ownerDocument
  const svg = element(doc, 'svg', { viewBox: '-110 -110 220 220', 'aria-hidden': 'true', focusable: 'false', class: 'absolute inset-0 size-full' })
  svg.setAttribute('data-wheel', 'svg-fallback')
  svg.appendChild(element(doc, 'circle', { r: 108, class: 'fill-royal-900 stroke-gold', 'stroke-width': 3 }))
  const rotor = element(doc, 'g', { transform: `rotate(${degrees(NEUTRAL_ROTATION)})` })
  EUROPEAN_WHEEL_ORDER.forEach((value, index) => {
    const centre = index * POCKET_ANGLE
    // A growing angle is clockwise on screen, so the outer arc uses sweep flag 1, the inner one 0.
    rotor.appendChild(element(doc, 'path', { d: sectorPath(centre - POCKET_ANGLE / 2, centre + POCKET_ANGLE / 2, 58, 100), class: `${fill[numberColor(value)]} stroke-gold`, 'stroke-width': 0.6 }))
    const label = element(doc, 'text', {
      transform: `rotate(${degrees(centre)}) translate(0 90)`,
      'text-anchor': 'middle',
      'dominant-baseline': 'central',
      'font-size': 8,
      'font-weight': 700,
      class: 'fill-pocket-numeral',
    })
    label.textContent = String(value)
    rotor.appendChild(label)
  })
  rotor.appendChild(element(doc, 'circle', { r: 56, class: 'fill-royal stroke-gold', 'stroke-width': 2 }))
  rotor.appendChild(element(doc, 'circle', { r: 10, class: 'fill-gold' }))
  svg.appendChild(rotor)
  const ball = element(doc, 'circle', { r: 4.5, cx: 0, cy: 70, class: 'fill-cream stroke-navy-950', 'stroke-width': 0.8, visibility: 'hidden' })
  svg.appendChild(ball)
  parent.appendChild(svg)

  let destroyed = false
  return {
    ready: Promise.resolve(),
    spinTo: async (winningNumber) => {
      const rotation = restingRotation(winningNumber) // RangeError for anything but 0–36
      if (destroyed) throw new Error('The wheel is not shown.')
      rotor.setAttribute('transform', `rotate(${degrees(rotation)})`)
      ball.setAttribute('visibility', 'visible')
    },
    setReducedMotion: () => undefined,
    destroy: () => {
      if (destroyed) return
      destroyed = true
      svg.remove()
    },
  }
}
