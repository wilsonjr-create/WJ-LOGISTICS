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

## Design foundation

The WJ Logistics interface follows an industrial premium direction:
graphite surfaces, steel-blue accents and silver brand geometry.

Shared design tokens are defined in `src/styles/tokens.css`.

Reusable components are located in `src/shared/components`:

- BrandMark: local vector brand asset.
- Button: native button semantics, visual variants and loading state.
- StatusBadge: semantic color and readable status text.
- Panel: accessible named content region.

The approved brand direction combines transport, geolocation and connected technology.
The application uses a local system font stack and does not download
external fonts.

The foundation includes reduced-motion handling and visible keyboard focus.
It does not yet provide authenticated operational functionality.

Frontend source files use LF line endings for cross-platform consistency.

### Brand assets

The approved visual concept combines a truck silhouette,
connected route geometry, a geolocation marker and the WJ monogram.

The operational SVG assets are a simplified vector interpretation
of the approved institutional concept.

- `/brand/wj-mark.svg`: primary transport technology mark.
- `/brand/wj-lockup.svg`: horizontal vector brand lockup.
- `/favicon.svg`: compact monogram for small surfaces.

The BrandMark component supports mark, lockup and compact variants.

All vector assets are hosted locally without external image requests.
The original metallic institutional artwork is not bundled yet.
