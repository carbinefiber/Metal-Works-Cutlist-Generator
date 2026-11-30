FROM node:18-alpine

WORKDIR /app

# Install dependencies first (caching)
COPY package*.json ./
RUN npm install --save-dev vite @vitejs/plugin-react

# Copy source code
COPY dev-server/ ./src/
COPY public/ ./public/

EXPOSE 5173

CMD ["npx", "vite", "serve", "--host", "0.0.0.0", "--port", "5173"]
