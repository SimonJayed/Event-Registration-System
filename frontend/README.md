# Event Desk frontend

React, TypeScript, Vite, Tailwind CSS, and React Router frontend for the Event
Registration System.

## Run locally

1. Start the Spring Boot backend on `http://localhost:8080`.
2. Copy `.env.example` to `.env`.
3. Install and start the frontend:

   ```powershell
   npm ci
   npm run dev
   ```

Vite proxies `/api` requests to `VITE_BACKEND_URL`. Set
`VITE_API_BASE_URL` to the backend API base path; it defaults to `/api`.
Production deployments should route the frontend and API through a same-origin
reverse proxy, or configure the backend's CORS policy for the deployment.

## Checks

```powershell
npm test
npm run lint
npm run build
```

Authentication uses the backend's HttpOnly session cookie. The frontend keeps
CSRF tokens in memory and sends them in the configured header for state-changing
requests. Ticket QR codes are generated in the browser from the returned ticket
code; no ticket data is persisted in browser storage.
