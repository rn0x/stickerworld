# Sticker World library admin — production container image.
# Build:   docker compose up -d --build
# Runtime data (public packs/catalog and private audit/tmp) lives on mounted volumes.
FROM node:26-alpine

ENV NODE_ENV=production \
    HOST=0.0.0.0 \
    PORT=8090 \
    PUBLIC_DIR=/app/public \
    DATA_DIR=/app/private

WORKDIR /app

# The server has zero npm dependencies; only application files are copied.
COPY package.json server.mjs ./
COPY static ./static
COPY site ./site

RUN mkdir -p /app/public /app/private && chown -R node:node /app

USER node

EXPOSE 8090

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD node -e "fetch('http://127.0.0.1:8090/healthz').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"

CMD ["node", "server.mjs", "serve"]
