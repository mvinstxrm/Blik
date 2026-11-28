package main

import (
	"context"
	"log/slog"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/blik-app/blik/backend/internal/auth"
	"github.com/blik-app/blik/backend/internal/config"
	"github.com/blik-app/blik/backend/internal/middleware"
	"github.com/blik-app/blik/backend/internal/server"
	"github.com/blik-app/blik/backend/internal/store"
	"github.com/redis/go-redis/v9"
)

func main() {
	logger := slog.New(slog.NewJSONHandler(os.Stdout, &slog.HandlerOptions{Level: slog.LevelInfo}))
	cfg := config.Load()

	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer stop()

	tm, err := auth.NewTokenManager(cfg.JWTEd25519Seed)
	if err != nil {
		logger.Error("failed_to_init_token_manager", "error", err)
		os.Exit(1)
	}

	var st store.Store
	if cfg.PostgresURL != "" {
		pg, err := store.NewPostgresStore(ctx, cfg.PostgresURL)
		if err != nil {
			logger.Warn("postgres_unavailable_using_memory_store", "error", err)
			st = store.NewMemoryStore()
		} else {
			defer pg.Close()
			st = pg
			logger.Info("connected_to_postgres")
		}
	} else {
		st = store.NewMemoryStore()
		logger.Info("running_with_in_memory_store")
	}

	var redisClient *redis.Client
	if cfg.RedisURL != "" {
		if opt, err := redis.ParseURL(cfg.RedisURL); err == nil {
			rc := redis.NewClient(opt)
			if err := rc.Ping(ctx).Err(); err == nil {
				redisClient = rc
				defer rc.Close()
				logger.Info("connected_to_redis")
			}
		}
	}

	limiter := middleware.NewRateLimiter(redisClient)
	otpProvider := auth.NewOTPProviderWithConfig(auth.OTPConfig{
		AccountSID:       cfg.TwilioAccountSID,
		AuthToken:        cfg.TwilioAuthToken,
		VerifyServiceSID: cfg.TwilioVerifyServiceID,
		FromNumber:       cfg.TwilioFromNumber,
		SMSGatewayURL:    cfg.SMSGatewayURL,
		SMSGatewayAPIKey: cfg.SMSGatewayAPIKey,
		SMSSenderID:      cfg.SMSSenderID,
	})
	srv := server.New(cfg, st, tm, otpProvider, limiter)

	httpServer := &http.Server{
		Addr:              cfg.Addr,
		Handler:           middleware.PrivacyLogger(logger, srv.Handler()),
		ReadHeaderTimeout: 10 * time.Second,
		WriteTimeout:      30 * time.Second,
		IdleTimeout:       120 * time.Second,
	}

	go func() {
		logger.Info("blik_server_listening", "addr", cfg.Addr, "env", cfg.Env)
		if err := httpServer.ListenAndServe(); err != nil && err != http.ErrServerClosed {
			logger.Error("http_server_error", "error", err)
			os.Exit(1)
		}
	}()

	<-ctx.Done()
	shutdownCtx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	_ = httpServer.Shutdown(shutdownCtx)
	logger.Info("blik_server_stopped")
}
