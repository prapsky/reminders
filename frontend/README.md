# Frontend

Vite, React, TypeScript. Node 22.12 or later.

    npm ci --ignore-scripts
    npm run dev      # http://localhost:5173, passes /api on to http://localhost:8080
    npm test
    npm run lint
    npm run build    # type check, then dist/, which the backend serves

The server's content security policy is `default-src 'self'`: no inline script, inline style or outside file.
Talk to the backend only through `api()` in `src/api.ts`.
