FROM node:22-alpine
WORKDIR /app
COPY package.json ./
RUN npm install --omit=dev --no-audit --no-fund
COPY index.js ./
ENV NODE_ENV=production PORT=8080
USER node
CMD ["node", "--max-old-space-size=160", "index.js"]
