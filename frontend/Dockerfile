# Builds the website in two steps. Only the second one ends up on the server.
#
# Step 1 needs Node.js to turn the TypeScript into plain HTML, CSS and JavaScript.
FROM node:24-alpine AS build
WORKDIR /build
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
# Packs the text files once and thoroughly, so Nginx does not have to do it for every visitor.
RUN npm run build && find dist -type f \( -name "*.html" -o -name "*.js" -o -name "*.css" -o -name "*.svg" \) -exec gzip -9 -k {} +

# Step 2: Nginx hands out those files, and passes /api on to the backend.
FROM nginx:1.30-alpine
# System packages repaired since the base image was made.
RUN apk upgrade --no-cache
COPY nginx/ /etc/nginx/
COPY --from=build /build/dist /usr/share/nginx/html
# Folder for the HTTPS certificates. Nginx runs as its own user, not as root.
RUN mkdir -p /var/lib/acme && chown nginx /var/lib/acme
USER nginx
EXPOSE 8080 8443
