import type { NextConfig } from 'next'
import { PHASE_DEVELOPMENT_SERVER } from 'next/constants'

// next dev would otherwise write an AGENTS.md with instructions for coding agents
// into the repo on every start; agent rules for this project live in CLAUDE.md.
const baseConfig: NextConfig = {
  agentRules: false,
  experimental: { agentUpgrade: false },
}

// The production build is a static export (ADR-004): plain HTML/JS in out/,
// baked into the Spring Boot jar. There is no Node server at runtime, so the
// browser reaches /api same-origin on Spring itself.
const exportConfig: NextConfig = {
  ...baseConfig,
  output: 'export',
  // Spring serves /about/ as /about/index.html; without this it would need a forward.
  trailingSlash: true,
  // The image optimizer needs a Node server, which the export does not have.
  images: { unoptimized: true },
}

// Rewrites are ignored by the export, so the dev proxy to Spring on :8080
// lives only in the dev-server phase. In dev the page runs on :3000.
const devConfig: NextConfig = {
  ...baseConfig,
  // `scripts/dev.sh --lan` lets a phone in the same Wi-Fi play against this Mac.
  // Next.js blocks dev resources requested from any host but localhost, so the
  // Mac's LAN address is allowed here, and only when that opt-in set it.
  allowedDevOrigins: process.env.TRIANGLOBE_DEV_LAN_HOST ? [process.env.TRIANGLOBE_DEV_LAN_HOST] : [],
  async rewrites() {
    return [{ source: '/api/:path*', destination: 'http://localhost:8080/api/:path*' }]
  },
}

export default function config(phase: string): NextConfig {
  return phase === PHASE_DEVELOPMENT_SERVER ? devConfig : exportConfig
}
