package middleware

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"log/slog"
	"net"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"time"

	"github.com/blik-app/blik/backend/internal/auth"
	"github.com/redis/go-redis/v9"
)

type ctxKey string

const (
	UserIDKey    ctxKey = "user_id"
	SessionIDKey ctxKey = "session_id"
)

type RateLimiter struct {
	redis *redis.Client
	mu    sync.Mutex
	local map[string][]time.Time
}

func NewRateLimiter(redisClient *redis.Client) *RateLimiter {
	return &RateLimiter{
		redis: redisClient,
		local: make(map[string][]time.Time),
	}
}

func (rl *RateLimiter) Allow(ctx context.Context, key string, limit int, window time.Duration) (bool, int) {
	if rl.redis != nil {
		pipe := rl.redis.TxPipeline()
		incr := pipe.Incr(ctx, "rl:"+key)
		pipe.Expire(ctx, "rl:"+key, window)
		if _, err := pipe.Exec(ctx); err == nil {
			count := int(incr.Val())
			if count > limit {
				ttl, _ := rl.redis.TTL(ctx, "rl:"+key).Result()
				sec := int(ttl.Seconds())
				if sec <= 0 {
					sec = int(window.Seconds())
				}
				return false, sec
			}
			return true, 0
		}
	}

	rl.mu.Lock()
	defer rl.mu.Unlock()
	now := time.Now()
	cutoff := now.Add(-window)
	var kept []time.Time
	for _, ts := range rl.local[key] {
		if ts.After(cutoff) {
			kept = append(kept, ts)
		}
	}
	if len(kept) >= limit {
		rl.local[key] = kept
		retry := int(time.Until(kept[0].Add(window)).Seconds())
		if retry < 1 {
			retry = 1
		}
		return false, retry
	}
	rl.local[key] = append(kept, now)
	return true, 0
}

func WriteRateLimitExceeded(w http.ResponseWriter, retryAfterSec int) {
	w.Header().Set("Retry-After", strconv.Itoa(retryAfterSec))
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(http.StatusTooManyRequests)
	_, _ = w.Write([]byte(`{"error":"rate_limit_exceeded"}`))
}

func RequireAuth(tm *auth.TokenManager, next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		raw := strings.TrimSpace(r.Header.Get("Authorization"))
		if !strings.HasPrefix(raw, "Bearer ") {
			http.Error(w, `{"error":"missing_bearer_token"}`, http.StatusUnauthorized)
			return
		}
		tok := strings.TrimPrefix(raw, "Bearer ")
		claims, err := tm.VerifyAccessToken(tok)
		if err != nil {
			http.Error(w, `{"error":"invalid_token"}`, http.StatusUnauthorized)
			return
		}
		ctx := context.WithValue(r.Context(), UserIDKey, claims.UserID)
		ctx = context.WithValue(ctx, SessionIDKey, claims.SessionID)
		next.ServeHTTP(w, r.WithContext(ctx))
	})
}

func ClientIP(r *http.Request) string {
	if fwd := strings.TrimSpace(r.Header.Get("X-Forwarded-For")); fwd != "" {
		parts := strings.Split(fwd, ",")
		return strings.TrimSpace(parts[0])
	}
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		return r.RemoteAddr
	}
	return host
}

// PrivacyLogger logs HTTP method, path, status, and duration WITHOUT PII (no phone numbers, plaintext, or raw IPs).
func PrivacyLogger(logger *slog.Logger, next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		start := time.Now()
		rec := &statusRecorder{ResponseWriter: w, status: http.StatusOK}
		next.ServeHTTP(rec, r)
		ipHash := sha256.Sum256([]byte(ClientIP(r)))
		logger.Info("http_request",
			"method", r.Method,
			"path", r.URL.Path,
			"status", rec.status,
			"duration_ms", time.Since(start).Milliseconds(),
			"ip_hash", hex.EncodeToString(ipHash[:8]),
		)
	})
}

type statusRecorder struct {
	http.ResponseWriter
	status int
}

func (sr *statusRecorder) WriteHeader(code int) {
	sr.status = code
	sr.ResponseWriter.WriteHeader(code)
}
