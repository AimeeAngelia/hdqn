# syntax=docker/dockerfile:1.7
FROM node:22-alpine AS web-builder
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json* ./
RUN if [ -f package-lock.json ]; then npm ci; else npm install; fi
COPY frontend/ ./
RUN npm run build

FROM nginx:1.27-alpine
COPY deploy/nginx/docker.conf /etc/nginx/conf.d/default.conf
COPY portal/ /usr/share/nginx/html/
COPY --from=web-builder /web/dist/ /usr/share/nginx/html/app/
EXPOSE 80
HEALTHCHECK --interval=15s --timeout=3s --start-period=5s --retries=3 \
  CMD wget -qO- http://127.0.0.1/ >/dev/null || exit 1
