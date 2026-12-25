# ---- build ----
FROM node:24-alpine AS build
WORKDIR /src
COPY package*.json ./
RUN npm ci
COPY . .
RUN npx ng build --configuration production

# ---- serve ----
# runs as the non-root "nginx" user and listens on 8080
FROM nginxinc/nginx-unprivileged:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY security-headers.conf proxy-backend.conf /etc/nginx/snippets/
COPY --from=build /src/dist/frontend/browser /usr/share/nginx/html
EXPOSE 8080
