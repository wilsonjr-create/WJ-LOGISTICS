# WJ Logistics Frontend

React and TypeScript web application for the WJ Logistics platform.

## Requirements

- Node.js 26.13.1 LTS
- npm 11.20.0

## Development

```bash
npm ci
npm run dev
```

## Quality checks

```bash
npm run check
```

The quality pipeline includes strict TypeScript checking,
ESLint, Prettier, component tests, coverage gates and
a production build.

## Architecture

- `src/app`: application initialization and composition.
- `src/styles`: shared visual foundations.
- `src/test`: testing infrastructure.

Business features will be introduced progressively.

## Current scope

This checkpoint provides the engineering foundation only.
Authentication, fleet operations, tracking and financial
features are not yet connected.

The initial development server is local-only HTTP.
Authenticated backend integration will require the
approved HTTPS configuration. Never disable TLS
certificate validation or store authentication tokens
in persistent browser storage.

## Browser verification

Install Chromium with:

```bash
npx playwright install chromium
```

Build and execute browser tests with:

```bash
npm run build
npm run test:e2e
```

The browser suite verifies local development and production preview.
The foundation favicon is temporary.
