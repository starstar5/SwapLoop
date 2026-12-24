FROM node:22-alpine AS build
WORKDIR /app
COPY package.json pnpm-lock.yaml ./
RUN corepack enable && pnpm install --frozen-lockfile
COPY index.html components.d.ts tsconfig*.json vite.config.ts ./
COPY public/ public/
COPY src/ src/
RUN pnpm build

FROM nginx:1.28-alpine AS web
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80

# Optional target for machines with a local Vite build and a cached Nginx image.
FROM web AS prebuilt
COPY dist/ /usr/share/nginx/html/

FROM web AS production
COPY --from=build /app/dist/ /usr/share/nginx/html/
