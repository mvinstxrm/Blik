# syntax=docker/dockerfile:1
FROM golang:1.23-alpine AS builder

WORKDIR /src
RUN apk add --no-cache git ca-certificates

COPY go.mod ./
COPY . .
RUN go mod tidy && go mod download && \
    CGO_ENABLED=0 GOOS=linux go build -trimpath -ldflags="-s -w" -o /out/blik-server ./cmd/blik-server

FROM alpine:3.21
RUN apk add --no-cache ca-certificates tzdata && \
    addgroup -S blik && adduser -S -G blik blik

WORKDIR /app
COPY --from=builder /out/blik-server /app/blik-server
COPY migrations /app/migrations

USER blik
EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=3s --start-period=5s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1

ENTRYPOINT ["/app/blik-server"]
