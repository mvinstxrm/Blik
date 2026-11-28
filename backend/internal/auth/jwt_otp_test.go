package auth

import "testing"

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
