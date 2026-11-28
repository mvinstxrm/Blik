package server

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/blik-app/blik/backend/internal/auth"
	"github.com/blik-app/blik/backend/internal/config"
	"github.com/blik-app/blik/backend/internal/middleware"
	"github.com/blik-app/blik/backend/internal/models"
	"github.com/blik-app/blik/backend/internal/store"
)

func TestAuthRegisterAndProtectedRoutes(t *testing.T) {
	cfg := config.Load()
	st := store.NewMemoryStore()
	tm, _ := auth.NewTokenManager("")
	otp := auth.NewOTPProvider("", "", "")
	lim := middleware.NewRateLimiter(nil)
	srv := New(cfg, st, tm, otp, lim)
	h := srv.Handler()

	// 1. Unauthenticated /v1/users/me must fail 401
	req := httptest.NewRequest(http.MethodGet, "/v1/users/me", nil)
	rec := httptest.NewRecorder()
	h.ServeHTTP(rec, req)
	if rec.Code != http.StatusUnauthorized {
		t.Fatalf("expected 401, got %d", rec.Code)
	}

	// 2. Register user
	regBody, _ := json.Marshal(models.RegisterRequest{
		Phone:          "+79991234567",
		Nickname:       "Tester",
		BID:            "bID_tester_99",
		IdentityKey:    "ik_pub",
		SignedPreKey:   "spk_pub",
		OneTimePreKeys: []string{"otk1"},
	})
	req = httptest.NewRequest(http.MethodPost, "/v1/auth/register", bytes.NewReader(regBody))
	rec = httptest.NewRecorder()
	h.ServeHTTP(rec, req)
	if rec.Code != http.StatusCreated {
		t.Fatalf("expected 201, got %d: %s", rec.Code, rec.Body.String())
	}

	var regResp models.RegisterResponse
	if err := json.Unmarshal(rec.Body.Bytes(), &regResp); err != nil {
		t.Fatal(err)
	}

	// 3. Authenticated /v1/users/me succeeds
	req = httptest.NewRequest(http.MethodGet, "/v1/users/me", nil)
	req.Header.Set("Authorization", "Bearer "+regResp.AccessToken)
	rec = httptest.NewRecorder()
	h.ServeHTTP(rec, req)
	if rec.Code != http.StatusOK {
		t.Fatalf("expected 200, got %d", rec.Code)
	}
}
