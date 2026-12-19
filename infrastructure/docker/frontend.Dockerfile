# syntax=docker/dockerfile:1
# Frontend image: Node build of the SPA -> unprivileged nginx that serves it and proxies /api.
# Build context: frontend/ (see infrastructure/docker-compose.yml).
# The nginx configuration comes from infrastructure/nginx/ through the "nginxconf" named context.

FROM node:22-alpine AS build
WORKDIR /workspace
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# nginx-unprivileged runs as uid 101 and listens on 8080 (no root, no privileged port).
FROM nginxinc/nginx-unprivileged:1.27-alpine AS runtime
COPY --from=nginxconf default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /workspace/dist /usr/share/nginx/html
USER 101
EXPOSE 8080
