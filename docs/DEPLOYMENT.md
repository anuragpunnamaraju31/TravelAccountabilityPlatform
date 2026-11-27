# Deployment guide

Status: **the Docker images and `docker-compose.yml` were written but have not been built or run** (Docker was not available on the development machine). Treat the first `docker compose up --build` as the real test and report any failure. Flyway V1-V4 and Hibernate `ddl-auto=validate` **were verified against a live MySQL** on the development machine (the backend started cleanly and a 48/48 live HTTP end-to-end run passed against MySQL + Spring Boot + FastAPI + Vite). The MySQL version used is not recorded here (MySQL 8.x assumed); the containerised MySQL in `docker-compose.yml` has not been run.

Topology:

```
Browser --HTTPS--> Cloudflare Pages (React SPA)
Browser --HTTPS--> Cloudflare Tunnel --> backend :8080 (Spring Boot) --> mysql :3306
                                                         \--> ai-service :8001 (FastAPI, internal only)
```

The browser only ever talks to Spring Boot. MySQL and the AI service are never exposed.

## 0. Prerequisites and secrets

1. Install Docker Desktop (or Docker Engine + Compose v2).
2. Create your local config from the template and fill in every placeholder:

   ```bash
   cp .env.example .env
   ```

   - `JWT_SECRET`: 32+ random characters (`openssl rand -base64 48`).
   - `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `AI_SERVICE_INTERNAL_TOKEN`: long random values.
   - `LLM_API_KEY` / `LLM_MODEL`: optional. Leave empty to run the AI features locally without any external provider.

   `.env` is git-ignored. Never commit it, and never put these values in `VITE_*` variables (those are public in the browser bundle).

## 1. Run everything locally

```bash
docker compose up --build
```

- API: <http://localhost:8080> (health: `/actuator/health`)
- Flyway creates the schema on first start; data persists in the `mysql-data` volume.
- Start the frontend against it:

  ```bash
  cd frontend
  cp .env.example .env.local        # VITE_API_BASE_URL=http://localhost:8080
  npm install
  npm run dev                        # http://localhost:5173 (already in the default CORS allow-list)
  ```

Useful commands: `docker compose logs -f backend`, `docker compose down` (keep data), `docker compose down -v` (delete the database).

## 2. Deploy the frontend to Cloudflare Pages

The build is a static Vite app. `frontend/public/_redirects` (`/* /index.html 200`) makes client-side routes such as `/trips/3` work on refresh.

Build settings (both methods): root directory `frontend`, build command `npm run build`, output directory `dist`.

**A. GitHub integration (recommended)**

1. Cloudflare dashboard -> Workers & Pages -> Create -> Pages -> Connect to Git -> select this repository.
2. Set the build settings above.
3. Add the environment variable `VITE_API_BASE_URL` = your public API origin from section 3 (for example `https://api.example.com`, no trailing slash). It is read at build time, so redeploy after changing it.
4. Deploy. Note the resulting `https://<project>.pages.dev` origin (or your custom domain).

**B. Direct upload with Wrangler**

```bash
cd frontend
VITE_API_BASE_URL=https://api.example.com npm run build
npx wrangler pages deploy dist --project-name travel-accountability
```

Then **allow the Pages origin in the backend**: set `CORS_ALLOWED_ORIGINS=https://<project>.pages.dev` (comma-separate several; wildcards are rejected) in `.env` and run `docker compose up -d backend`.

The "quick demo sign-in" buttons are hidden in production builds. Set `VITE_ENABLE_DEMO=true` only for a throw-away demo deployment.

## 3. Expose the Dockerized API over HTTPS with Cloudflare Tunnel

No inbound ports, TLS certificates or public IP are needed; `cloudflared` makes an outbound connection.

1. Cloudflare dashboard -> Zero Trust -> Networks -> Tunnels -> Create a tunnel (Cloudflared). Copy the tunnel **token**.
2. In the tunnel's *Public hostname* tab add a hostname such as `api.example.com` with service type `HTTP` and URL `backend:8080` (the compose service name; `cloudflared` runs on the same Docker network).
3. Put the token in `.env`:

   ```
   CLOUDFLARE_TUNNEL_TOKEN=<token>
   ```

4. Start the stack with the tunnel profile:

   ```bash
   docker compose --profile tunnel up -d --build
   ```

5. Verify: `curl https://api.example.com/actuator/health` returns `{"status":"UP"}`.
6. Set `VITE_API_BASE_URL=https://api.example.com` for the Pages build (section 2) and the Pages origin in `CORS_ALLOWED_ORIGINS`.

Quick trial without a domain: `cloudflared tunnel --url http://localhost:8080` prints a temporary `https://*.trycloudflare.com` URL (not for real use).

## 4. Maps and images

- The frontend loads map tiles from OpenStreetMap (`tile.openstreetmap.org`) and destination photos from Wikimedia Commons. No API keys are involved. Browsers must be able to reach those hosts; if they cannot, maps show pins on a blank background and photos fall back to gradient cards.
- OpenStreetMap's tile usage policy is meant for light use. For a high-traffic deployment, switch to a tile provider you have an agreement with.
- If you serve the SPA with your own Content-Security-Policy, allow `img-src` for `tile.openstreetmap.org`, `*.tile.openstreetmap.org`, `commons.wikimedia.org` and `upload.wikimedia.org` / `thumb.wikimedia.org`.

## 5. Production checklist

- [ ] All secrets are random, unique to this deployment, and only in `.env` / the Cloudflare dashboard.
- [ ] `CORS_ALLOWED_ORIGINS` lists only your real frontend origin(s).
- [ ] MySQL port is not published (it is not, in the provided compose file).
- [ ] Back up the `mysql-data` volume.
- [ ] Set `RATE_LIMIT_CLIENT_IP_HEADER=CF-Connecting-IP` when the API is behind Cloudflare Tunnel. The backend limits `/api/v1/auth/**` to `AUTH_RATE_LIMIT_PER_MINUTE` (default 20) requests per client IP and answers 429 `RATE_LIMITED`; without the header every user behind the tunnel shares one bucket. The limiter is in-memory per backend instance. Add Cloudflare WAF/rate rules as a second layer (not provided by this repository).
- [ ] SMTP is optional: without `SPRING_MAIL_HOST` and `NOTIFICATION_EMAIL_FROM`, alert dispatches are only recorded as "logged".

## Troubleshooting

| Symptom | Likely cause |
|---|---|
| Backend exits at start with a JWT error | `JWT_SECRET` missing or shorter than 32 characters |
| Backend restarts, "Communications link failure" | MySQL not healthy yet; check `docker compose logs mysql` |
| Browser shows CORS errors | Frontend origin missing from `CORS_ALLOWED_ORIGINS` (exact scheme + host, no trailing slash) |
| Recommendations / Q&A return "unavailable" | AI service down or `AI_SERVICE_INTERNAL_TOKEN` mismatch; core features still work by design |
| Refreshing `/trips/3` on Pages gives 404 | `_redirects` file missing from the build output |
