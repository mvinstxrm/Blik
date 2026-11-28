# Blik API Overview

The canonical OpenAPI 3.1 specification is maintained in [`/openapi/blik.openapi.yaml`](../openapi/blik.openapi.yaml).

## Authentication Flow

1. `POST /v1/auth/request-otp` `{ phone, installId }`
   - Rate limited: **3 per 10 minutes** per hashed phone, **10 per hour** per IP (`429 Retry-After`).
   - Sends SMS via Twilio Verify with sender `"Blik ID"`.
2. `POST /v1/auth/verify-otp` `{ phone, code, installId }`
   - Returns EdDSA 15-minute `accessToken`, 30-day rotating `refreshToken`, `sessionId`, and `accountExists`.
3. `POST /v1/auth/register` `{ phone, nickname, bID, avatarUrl, identityKey, signedPreKey, oneTimePreKeys[] }`
   - Only invoked if `accountExists == false`. Enforces `^bID_[a-zA-Z0-9_]{4,20}$`, case-insensitive uniqueness, and reserved word blocking.

## WebSocket Events (`/ws`)

Client/server exchange JSON frames over `wss://api.blik.app/ws` with a 30-second ping/pong heartbeat:

- `bid.check` -> `bid.availability` (`{ bID, available }`)
- `message.new`, `message.delivered`, `message.read`
- `typing.start`, `typing.stop`, `presence.update`
- `call.incoming`, `call.accepted`, `call.ended`
- `moment.new`, `channel.post`
