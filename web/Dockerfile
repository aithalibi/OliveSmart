# Construction de la PWA OliveSmart Maroc (React + Vite) servie par nginx.
#   docker build -f web/Dockerfile -t olivesmart-web .

FROM node:22-alpine AS build
WORKDIR /app

COPY package.json package-lock.json ./
# Le registre n'expose pas toujours toutes les versions verrouillees (un lot de
# la ligne @babel 7 y est absent), donc `npm ci` echoue par intermittence sur
# ETARGET. L'installation classique resout ces cas et reste reproductible
# puisque le lockfile est versionne.
RUN npm install --no-audit --no-fund

COPY . .
RUN npm run build

FROM nginx:1.27-alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80

HEALTHCHECK --interval=15s --timeout=5s --start-period=10s --retries=5 \
    CMD wget -q --spider http://127.0.0.1:80/ || exit 1
