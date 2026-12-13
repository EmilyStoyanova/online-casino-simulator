import { describe, expect, it } from 'vitest'
import vercelJson from '../vercel.json?raw'

/**
 * The Vercel deployment (`vercel.json`): the SPA and its API on one origin. `/api/*` is proxied to the
 * backend on Render, everything else that is not a built file is served `index.html` (React Router).
 *
 * The configuration uses `routes`, because only routes can set a request header (the origin secret):
 * Vercel evaluates them in order; a matching route with `continue` adds its response headers and goes
 * on, a matching route with `dest` ends the routing; `{ "handle": "filesystem" }` serves built files, so
 * the routes after it apply only to paths without a file. `src` is a regular expression, matched without
 * regard to case. Vercel does not allow `routes` together with `rewrites` or `headers`.
 */
interface Transform {
  type: string
  op: string
  target: { key: string }
  args: string
  env?: string[]
}
interface Route {
  src?: string
  dest?: string
  headers?: Record<string, string>
  continue?: boolean
  handle?: string
  transforms?: Transform[]
}
interface VercelConfig {
  routes: Route[]
  [key: string]: unknown
}

const config = JSON.parse(vercelJson) as VercelConfig
const BACKEND = 'https://online-casino-simulator.onrender.com'
/** Files of the production build (`dist`). */
const BUILT_FILES = new Set(['/index.html', '/assets/index-a1b2c3.js', '/assets/index-d4e5f6.css'])

interface Served {
  /** A built file, a destination, or `undefined` (404). */
  target: string | undefined
  /** Response headers, lower-case names. */
  headers: Record<string, string>
  /** The route that ended the routing, if any. */
  route: Route | undefined
}

/** What Vercel serves for `path`. */
function serve(path: string): Served {
  const headers: Record<string, string> = {}
  for (const route of config.routes) {
    if (route.handle === 'filesystem') {
      if (BUILT_FILES.has(path)) return { target: path, headers, route: undefined }
      continue
    }
    const match = new RegExp(route.src ?? '', 'i').exec(path)
    if (!match) continue
    for (const [key, value] of Object.entries(route.headers ?? {})) headers[key.toLowerCase()] = value
    if (route.continue) continue
    if (route.dest !== undefined) {
      const target = route.dest.replace(/\$(\d+)/g, (_, group: string) => match[Number(group)] ?? '')
      return { target, headers, route }
    }
  }
  return { target: undefined, headers, route: undefined }
}

const route = (path: string) => serve(path).target
const headersFor = (path: string) => serve(path).headers
const routesWithDestination = () => config.routes.filter((r) => r.dest !== undefined)

describe('vercel.json routing', () => {
  it.each([
    '/api/v1/auth/csrf',
    '/api/v1/auth/login',
    '/api/v1/auth/logout',
    '/api/v1/auth/register',
    '/api/v1/auth/registration/complete',
    '/api/v1/auth/email-verification/confirm',
    '/api/v1/users/me',
    '/api/v1/system/status',
    '/api/v1/interests',
  ])('sends %s to the same path on the backend', (path) => {
    expect(route(path)).toBe(`${BACKEND}${path}`)
  })

  it('serves the SPA for every client-side route, including unknown ones (React Router shows 404)', () => {
    for (const path of [
      '/',
      '/login',
      '/register',
      '/check-email',
      '/complete-registration',
      '/verify-email',
      '/profile',
      '/profile/',
      '/roulette',
      '/wallet',
      '/wallet/',
      '/no/such/page',
      '/apiary',
      '/assets',
    ]) {
      expect(route(path), path).toBe('/index.html')
    }
  })

  it('never serves the SPA for API paths or missing build files', () => {
    // index.html as an API answer or a script would hide the real error.
    for (const path of ['/api', '/api/', '/assets/missing.js']) {
      expect(route(path), path).not.toBe('/index.html')
    }
    expect(route('/api')).toBeUndefined()
    expect(route('/assets/missing.js')).toBeUndefined()
  })

  it('serves built files directly and checks the API route before the SPA fallback', () => {
    expect(route('/assets/index-a1b2c3.js')).toBe('/assets/index-a1b2c3.js')
    expect(routesWithDestination().map((r) => r.dest)).toEqual([`${BACKEND}/api/$1`, '/index.html'])
    const filesystem = config.routes.findIndex((r) => r.handle === 'filesystem')
    expect(config.routes.findIndex((r) => r.dest === '/index.html')).toBeGreaterThan(filesystem)
  })

  it('proxies to one fixed HTTPS backend and only under /api', () => {
    const external = routesWithDestination().filter((r) => /^[a-z]+:/i.test(r.dest ?? ''))
    expect(external).toHaveLength(1)
    expect(new URL(external[0]?.dest?.replace('$1', 'x') ?? '').origin).toBe(BACKEND)
    expect(external[0]?.dest?.startsWith(`${BACKEND}/api/`)).toBe(true)
  })

  it('uses routes only: Vercel rejects them together with rewrites or headers', () => {
    expect(config).not.toHaveProperty('rewrites')
    expect(config).not.toHaveProperty('headers')
    expect(config).not.toHaveProperty('redirects')
  })
})

describe('vercel.json origin secret', () => {
  it('sets X-Origin-Secret on proxied API requests from the ORIGIN_SECRET environment variable', () => {
    const served = serve('/api/v1/auth/login')
    expect(served.route?.transforms).toEqual([
      {
        type: 'request.headers',
        op: 'set', // replaces any value a visitor sends
        target: { key: 'x-origin-secret' },
        args: '$ORIGIN_SECRET',
        env: ['ORIGIN_SECRET'],
      },
    ])
  })

  it('sends the secret nowhere else and never as a response header', () => {
    const withTransforms = config.routes.filter((r) => r.transforms !== undefined)
    expect(withTransforms).toHaveLength(1)
    expect(withTransforms[0]?.dest?.startsWith(`${BACKEND}/api/`)).toBe(true)
    for (const path of ['/', '/login', '/assets/index-a1b2c3.js', '/api/v1/auth/login']) {
      expect(Object.keys(headersFor(path)).filter((key) => key.includes('secret')), path).toEqual([])
    }
  })

  it('contains no secret value: only the name of the Vercel environment variable', () => {
    const withoutReference = vercelJson.replaceAll('$ORIGIN_SECRET', '').replaceAll('"ORIGIN_SECRET"', '').replaceAll('x-origin-secret', '')
    expect(withoutReference).not.toMatch(/VITE_|secret|password|token/i)
  })
})

describe('vercel.json headers', () => {
  it('never lets the CDN cache API answers (they set session and CSRF cookies)', () => {
    expect(headersFor('/api/v1/auth/login')).toEqual({ 'x-vercel-enable-rewrite-caching': '0' })
  })

  it('adds no CORS headers: the browser only ever talks to its own origin', () => {
    for (const path of ['/', '/api/v1/auth/login']) {
      expect(Object.keys(headersFor(path)).filter((key) => key.startsWith('access-control-'))).toEqual([])
    }
  })

  it('protects the pages with a strict Content-Security-Policy', () => {
    for (const path of ['/login', '/complete-registration', '/verify-email', '/assets/index-a1b2c3.js']) {
      const csp = headersFor(path)['content-security-policy'] ?? ''
      const directives = Object.fromEntries(
        csp.split(';').map((directive) => {
          const [name = '', ...values] = directive.trim().split(/\s+/)
          return [name, values.join(' ')]
        }),
      )

      expect(directives, path).toMatchObject({
        'default-src': "'self'",
        'script-src': "'self'",
        'connect-src': "'self'",
        'object-src': "'none'",
        'base-uri': "'none'",
        'frame-ancestors': "'none'",
        // Only YouTube's privacy-enhanced embed may be framed (Academy video library).
        'frame-src': 'https://www.youtube-nocookie.com',
      })
      expect(csp, path).not.toMatch(/unsafe-inline|unsafe-eval|\*/)
    }
  })

  it('sends no referrer to other sites but keeps the Origin of same-origin POSTs', () => {
    // The backend accepts login and logout only with the exact frontend origin (VercelProxyIT). The
    // Fetch standard serializes the Origin of POSTs from a `no-referrer` page as `null`, which the
    // backend rejects; `same-origin` never does that for the page's own requests.
    expect(headersFor('/')['referrer-policy']).toBe('same-origin')
    expect(headersFor('/')).toMatchObject({ 'x-content-type-options': 'nosniff', 'x-frame-options': 'DENY' })
  })

  it('caches only the content-hashed build files for long', () => {
    expect(headersFor('/assets/index-a1b2c3.js')['cache-control']).toBe('public, max-age=31536000, immutable')
    expect(headersFor('/index.html')['cache-control']).toBeUndefined()
    expect(headersFor('/login')['cache-control']).toBeUndefined()
  })
})

describe('vercel.json build', () => {
  it('builds the Vite app from this directory and defines no environment variables', () => {
    expect(config).toMatchObject({
      framework: 'vite',
      installCommand: 'npm ci',
      buildCommand: 'npm run build',
      outputDirectory: 'dist',
    })
    // Variables belong in the dashboard; VITE_* ones end up in the public bundle.
    expect(config).not.toHaveProperty('env')
    expect(config).not.toHaveProperty('build')
  })
})
