# syntax=docker/dockerfile:1

# ---- Build stage ----------------------------------------------------------------------------
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# ---- Runtime stage: static files + reverse proxy for /api -----------------------------------
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html
ENV MINEFLOW_API_UPSTREAM=http://backend:8080
EXPOSE 80
