FROM node:22-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
ARG VITE_API_URL=/api
ARG VITE_KEYCLOAK_URL=http://192.168.1.105:8085
ARG VITE_KEYCLOAK_REALM=tsh
ARG VITE_KEYCLOAK_CLIENT_ID=tsh-web
ARG VITE_USE_MOCKS=false
RUN npm run build
FROM nginx:alpine
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
