# Frontend

Vite, React, TypeScript. Node 22.12 or later.

    npm ci --ignore-scripts
    npm run dev      # http://localhost:5173, passes /api on to http://localhost:8080
    npm test
    npm run lint
    npm run build    # type check, then dist/, which the backend serves

The server's content security policy is `default-src 'self'`: no inline script, inline style or outside file.
Talk to the backend only through `api()` in `src/api.ts`.

Pages: `src/App.tsx` maps each path to a page; link with `Link` and move with `navigate` from `src/router.tsx`. Form fields use `src/Field.tsx`.
Every page but those in `openPages` (`App.tsx`) needs an account; a `signed_out` reply to any `api()` call leads to `/sign-in`.
