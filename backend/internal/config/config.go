package config

import (
	"os"
	"strings"
)

type Config struct {
	Addr                  string
	Env                   string
	PostgresURL           string
	RedisURL              string
	JWTEd25519Seed        string
	S3Endpoint            string
	S3PublicEndpoint      string
	S3Bucket              string
	S3Region              string
	S3AccessKey           string
	S3SecretKey           string
	TwilioAccountSID      string
	TwilioAuthToken       string
	TwilioVerifyServiceID string
	TwilioFromNumber      string
	SMSGatewayURL         string
	SMSGatewayAPIKey      string
	SMSSenderID           string
	LiveKitURL            string
	LiveKitAPIKey         string
	LiveKitAPISecret      string
	TenorAPIKey           string
}

func Load() Config {
	return Config{
		Addr:                  envOr("BLIK_ADDR", ":8080"),
		Env:                   envOr("BLIK_ENV", "development"),
		PostgresURL:           os.Getenv("POSTGRES_URL"),
		RedisURL:              os.Getenv("REDIS_URL"),
		JWTEd25519Seed:        os.Getenv("JWT_ED25519_SEED"),
		S3Endpoint:            envOr("S3_ENDPOINT", "http://localhost:9000"),
		S3PublicEndpoint:      envOr("S3_PUBLIC_ENDPOINT", "http://localhost:9000"),
		S3Bucket:              envOr("S3_BUCKET", "blik-encrypted-media"),
		S3Region:              envOr("S3_REGION", "us-east-1"),
		S3AccessKey:           envOr("S3_ACCESS_KEY", "minioadmin"),
		S3SecretKey:           envOr("S3_SECRET_KEY", "minioadmin"),
		TwilioAccountSID:      strings.TrimSpace(os.Getenv("TWILIO_ACCOUNT_SID")),
		TwilioAuthToken:       strings.TrimSpace(os.Getenv("TWILIO_AUTH_TOKEN")),
		TwilioVerifyServiceID: strings.TrimSpace(os.Getenv("TWILIO_VERIFY_SERVICE_SID")),
		TwilioFromNumber:      strings.TrimSpace(os.Getenv("TWILIO_FROM_NUMBER")),
		SMSGatewayURL:         strings.TrimSpace(os.Getenv("SMS_GATEWAY_URL")),
		SMSGatewayAPIKey:      strings.TrimSpace(os.Getenv("SMS_GATEWAY_API_KEY")),
		SMSSenderID:           envOr("SMS_SENDER_ID", "Blik ID"),
		LiveKitURL:            envOr("LIVEKIT_URL", "wss://rtc.blik.app"),
		LiveKitAPIKey:         envOr("LIVEKIT_API_KEY", "devkey"),
		LiveKitAPISecret:      envOr("LIVEKIT_API_SECRET", "secret_livekit_dev_key_change_in_prod"),
		TenorAPIKey:           strings.TrimSpace(os.Getenv("TENOR_API_KEY")),
	}
}

func envOr(key, fallback string) string {
	if v := strings.TrimSpace(os.Getenv(key)); v != "" {
		return v
	}
	return fallback
}
