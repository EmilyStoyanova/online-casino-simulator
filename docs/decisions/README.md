# Architecture Decision Records

Significant technical decisions are recorded as short ADRs (context → decision → consequences).
A new ADR is added for every decision that is costly to reverse; accepted ADRs are superseded, not edited.

| ADR | Title | Status |
|---|---|---|
| [0001](0001-modular-monolith.md) | Modular monolith in a monorepo | Accepted |
| [0002](0002-technology-baseline.md) | Technology and dependency baseline | Accepted |
| [0003](0003-server-authoritative-game-logic.md) | Server-authoritative game logic and wallet | Accepted |
| [0004](0004-design-first-api.md) | Design-first REST API and layered module packages | Accepted (amended 2026-11-16: `model` package) |
| [0005](0005-architecture-rules-archunit.md) | Architecture rules with ArchUnit | Accepted |
| [0006](0006-session-authentication-security.md) | Session-based authentication and abuse protection | Accepted |
| [0007](0007-visual-design-system.md) | Visual design system | Proposed (2026-11-26) |
| [0008](0008-threejs-roulette-renderer.md) | Three.js roulette renderer with an SVG fallback | Accepted (2026-11-30) |
| [0009](0009-email-verification.md) | Email verification with email-first registration and a transactional outbox | Accepted (2026-12-05) |
| [0010](0010-multi-step-game-rounds.md) | Multi-step game rounds with stored inputs and step-based concurrency control | Accepted (2026-12-29) |

Next free number: **0011**. Numbers are never reused.
