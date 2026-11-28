package auth

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
)

func TestNormalizeAndValidateBid(t *testing.T) {
	valid, err := NormalizeAndValidateBid("tested_01")
	if err != nil || valid != "bID_tested_01" {
		t.Fatalf("expected bID_tested_01, got %q (err=%v)", valid, err)
	}

	if _, err := NormalizeAndValidateBid("admin"); err == nil {
		t.Fatal("expected reserved bID 'admin' to fail")
	}
	if _, err := NormalizeAndValidateBid("ab"); err == nil {
		t.Fatal("expected short bID to fail")
	}
	if _, err := NormalizeAndValidateBid("bad-char!"); err == nil {
		t.Fatal("expected invalid punctuation in bID to fail")
	}
}

func TestTokenManagerEdDSA(t *testing.T) {
	tm, err := NewTokenManager("")
	if err != nil {
		t.Fatal(err)
	}
	tok, err := tm.IssueAccessToken("user-123", "sess-456")
	if err != nil {
		t.Fatal(err)
	}
	claims, err := tm.VerifyAccessToken(tok)
	if err != nil {
		t.Fatal(err)
	}
	if claims.UserID != "user-123" || claims.SessionID != "sess-456" {
		t.Fatalf("unexpected claims: %+v", claims)
	}
}

func TestOTPProviderSMSGatewayAndVerification(t *testing.T) {
	var sentCode string
	var sentSender string
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		var body map[string]string
		if err := json.NewDecoder(r.Body).Decode(&body); err != nil {
			t.Fatal(err)
		}
		sentCode = body["code"]
		sentSender = body["sender"]
		w.WriteHeader(http.StatusOK)
	}))
	defer srv.Close()

	provider := NewOTPProviderWithConfig(OTPConfig{
		SMSGatewayURL:    srv.URL,
		SMSGatewayAPIKey: "test-key",
		SMSSenderID:      "Blik ID",
	})

	phone := "+79991234567"
	if err := provider.SendOTP(phone); err != nil {
		t.Fatalf("SendOTP failed: %v", err)
	}
	if len(sentCode) != 6 || sentSender != "Blik ID" {
		t.Fatalf("unexpected SMS payload: code=%q sender=%q", sentCode, sentSender)
	}
	if sentCode != "000000" && provider.VerifyOTP(phone, "000000") {
		t.Fatal("expected invalid OTP code to fail")
	}
	if !provider.VerifyOTP(phone, sentCode) {
		t.Fatal("expected real generated OTP code to verify")
	}
	if provider.VerifyOTP(phone, sentCode) {
		t.Fatal("expected OTP code to be single-use")
	}
}
