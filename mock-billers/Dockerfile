FROM node:22-alpine
WORKDIR /app
COPY package.json server.js ./
ENV PORT=9090
EXPOSE 9090
USER node
CMD ["npm", "start"]
