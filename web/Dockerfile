FROM node:22-alpine AS build
WORKDIR /src
COPY web/package.json web/package-lock.json ./
COPY web/tsconfig.json web/vite.config.ts web/index.html ./
COPY web/src ./src
RUN npm install && npm run build

FROM nginx:1.27-alpine
COPY web/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist /usr/share/nginx/html
COPY kb /usr/share/nginx/html/kb
EXPOSE 80
