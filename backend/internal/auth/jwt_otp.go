package auth

import (
	"bytes"
	"crypto/ed25519"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"math/big"
	"net/http"
	"net/url"
	"regexp"
	"strings"
	"sync"
	"time"

	"github.com/golang-jwt/jwt/v5"
)

var bidRegex = regexp.MustCompile(`^bID_[a-zA-Z0-9_]{4,20}$`)

var ReservedBids = map[string]struct{}{
	"admin":     {},
	"blik":      {},
	"support":   {},
	"help":      {},
	"system":    {},
	"security":  {},
	"alerts":    {},
	"official":  {},
	"mod":       {},
	"moderator": {},
}

func NormalizeAndValidateBid(raw string) (string, error) {
	trimmed := strings.TrimSpace(raw)
	if !strings.HasPrefix(trimmed, "bID_") {
		trimmed = "bID_" + strings.TrimPrefix(strings.ToLower(trimmed), "bid_")
	}
	if !bidRegex.MatchString(trimmed) {
		return "", errors.New("bID must match bID_[a-zA-Z0-9_]{4,20}")
	}
	suffix := strings.ToLower(strings.TrimPrefix(trimmed, "bID_"))
	if _, blocked := ReservedBids[suffix]; blocked {
		return "", errors.New("bID is reserved")
	}
	return trimmed, nil
}

func HashPhone(e164 string) string {
	sum := sha256.Sum256([]byte("blik-phone-v1:" + strings.TrimSpace(e164)))
	return hex.EncodeToString(sum[:])
}

func HashToken(token string) string {
	sum := sha256.Sum256([]byte(token))
	return hex.EncodeToString(sum[:])
}

type Claims struct {
	UserID    string `json:"uid"`
	SessionID string `json:"sid"`
	jwt.RegisteredClaims
}

type TokenManager struct {
	priv ed25519.PrivateKey
	pub  ed25519.PublicKey
}

func NewTokenManager(seedB64 string) (*TokenManager, error) {
	var seed []byte
	if seedB64 != "" {
		var err error
		seed, err = base64.StdEncoding.DecodeString(seedB64)
		if err != nil || len(seed) != ed25519.SeedSize {
			h := sha256.Sum256([]byte(seedB64))
			seed = h[:]
		}
	} else {
		seed = make([]byte, ed25519.SeedSize)
		if _, err := rand.Read(seed); err != nil {
			return nil, err
		}
	}
	priv := ed25519.NewKeyFromSeed(seed)
	pub := priv.Public().(ed25519.PublicKey)
	return &TokenManager{priv: priv, pub: pub}, nil
}

func (tm *TokenManager) IssueAccessToken(userID, sessionID string) (string, error) {
	now := time.Now().UTC()
	claims := Claims{
		UserID:    userID,
		SessionID: sessionID,
		RegisteredClaims: jwt.RegisteredClaims{
			Issuer:    "blik.app",
			Subject:   userID,
			IssuedAt:  jwt.NewNumericDate(now),
			ExpiresAt: jwt.NewNumericDate(now.Add(15 * time.Minute)),
		},
	}
	tok := jwt.NewWithClaims(jwt.SigningMethodEdDSA, claims)
	return tok.SignedString(tm.priv)
}

func (tm *TokenManager) VerifyAccessToken(tokenString string) (*Claims, error) {
	parsed, err := jwt.ParseWithClaims(tokenString, &Claims{}, func(token *jwt.Token) (any, error) {
		if _, ok := token.Method.(*jwt.SigningMethodEd25519); !ok {
			return nil, fmt.Errorf("unexpected signing method: %v", token.Header["alg"])
		}
		return tm.pub, nil
	})
	if err != nil {
		return nil, err
	}
	claims, ok := parsed.Claims.(*Claims)
	if !ok || !parsed.Valid {
		return nil, errors.New("invalid access token")
	}
	return claims, nil
}

func NewOpaqueRefreshToken() (string, error) {
	buf := make([]byte, 32)
	if _, err := rand.Read(buf); err != nil {
		return "", err
	}
	return base64.RawURLEncoding.EncodeToString(buf), nil
}

type otpEntry struct {
	code      string
	attempts  int
	expiresAt time.Time
}

type OTPConfig struct {
	AccountSID       string
	AuthToken        string
	VerifyServiceSID string
	FromNumber       string
	SMSGatewayURL    string
	SMSGatewayAPIKey string
	SMSSenderID      string
}

type OTPProvider interface {
	SendOTP(phone string) error
	VerifyOTP(phone, code string) bool
}

type TwilioOrLocalOTP struct {
	accountSID       string
	authToken        string
	serviceSID       string
	fromNumber       string
	smsGatewayURL    string
	smsGatewayAPIKey string
	smsSenderID      string
	mu               sync.Mutex
	localCodes       map[string]otpEntry
	httpClient       *http.Client
}

func NewOTPProvider(accountSID, authToken, serviceSID string) *TwilioOrLocalOTP {
	return NewOTPProviderWithConfig(OTPConfig{
		AccountSID:       accountSID,
		AuthToken:        authToken,
		VerifyServiceSID: serviceSID,
		SMSSenderID:      "Blik ID",
	})
}

func NewOTPProviderWithConfig(cfg OTPConfig) *TwilioOrLocalOTP {
	sender := strings.TrimSpace(cfg.SMSSenderID)
	if sender == "" {
		sender = "Blik ID"
	}
	return &TwilioOrLocalOTP{
		accountSID:       cfg.AccountSID,
		authToken:        cfg.AuthToken,
		serviceSID:       cfg.VerifyServiceSID,
		fromNumber:       cfg.FromNumber,
		smsGatewayURL:    cfg.SMSGatewayURL,
		smsGatewayAPIKey: cfg.SMSGatewayAPIKey,
		smsSenderID:      sender,
		localCodes:       make(map[string]otpEntry),
		httpClient:       &http.Client{Timeout: 8 * time.Second},
	}
}

func generateSixDigitOTP() (string, error) {
	n, err := rand.Int(rand.Reader, big.NewInt(900000))
	if err != nil {
		return "", err
	}
	return fmt.Sprintf("%06d", n.Int64()+100000), nil
}

func (o *TwilioOrLocalOTP) SendOTP(phone string) error {
	// 1. Twilio Verify API (hosted OTP generation & SMS delivery)
	if o.accountSID != "" && o.authToken != "" && o.serviceSID != "" {
		endpoint := fmt.Sprintf("https://verify.twilio.com/v2/Services/%s/Verifications", url.PathEscape(o.serviceSID))
		form := url.Values{}
		form.Set("To", phone)
		form.Set("Channel", "sms")
		form.Set("CustomFriendlyName", o.smsSenderID)
		req, err := http.NewRequest(http.MethodPost, endpoint, strings.NewReader(form.Encode()))
		if err != nil {
			return err
		}
		req.SetBasicAuth(o.accountSID, o.authToken)
		req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
		resp, err := o.httpClient.Do(req)
		if err != nil {
			return err
		}
		defer resp.Body.Close()
		if resp.StatusCode >= 300 {
			return fmt.Errorf("twilio verify failed: status %d", resp.StatusCode)
		}
		return nil
	}

	code, err := generateSixDigitOTP()
	if err != nil {
		return err
	}
	smsBody := fmt.Sprintf("%s: ваш код подтверждения %s", o.smsSenderID, code)

	// 2. Twilio Programmable Messaging SMS (TWILIO_FROM_NUMBER)
	if o.accountSID != "" && o.authToken != "" && o.fromNumber != "" {
		endpoint := fmt.Sprintf("https://api.twilio.com/2010-04-01/Accounts/%s/Messages.json", url.PathEscape(o.accountSID))
		form := url.Values{}
		form.Set("To", phone)
		form.Set("From", o.fromNumber)
		form.Set("Body", smsBody)
		req, err := http.NewRequest(http.MethodPost, endpoint, strings.NewReader(form.Encode()))
		if err != nil {
			return err
		}
		req.SetBasicAuth(o.accountSID, o.authToken)
		req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
		resp, err := o.httpClient.Do(req)
		if err != nil {
			return err
		}
		defer resp.Body.Close()
		if resp.StatusCode >= 300 {
			return fmt.Errorf("twilio sms failed: status %d", resp.StatusCode)
		}
	} else if o.smsGatewayURL != "" {
		// 3. Generic HTTP SMS Gateway / Webhook
		payload, _ := json.Marshal(map[string]string{
			"to":     phone,
			"sender": o.smsSenderID,
			"text":   smsBody,
			"code":   code,
		})
		req, err := http.NewRequest(http.MethodPost, o.smsGatewayURL, bytes.NewReader(payload))
		if err != nil {
			return err
		}
		req.Header.Set("Content-Type", "application/json")
		if o.smsGatewayAPIKey != "" {
			req.Header.Set("Authorization", "Bearer "+o.smsGatewayAPIKey)
		}
		resp, err := o.httpClient.Do(req)
		if err != nil {
			return err
		}
		defer resp.Body.Close()
		if resp.StatusCode >= 300 {
			return fmt.Errorf("sms gateway failed: status %d", resp.StatusCode)
		}
	}

	o.mu.Lock()
	defer o.mu.Unlock()
	o.localCodes[HashPhone(phone)] = otpEntry{
		code:      code,
		attempts:  0,
		expiresAt: time.Now().Add(5 * time.Minute),
	}
	return nil
}

func (o *TwilioOrLocalOTP) VerifyOTP(phone, code string) bool {
	if o.accountSID != "" && o.authToken != "" && o.serviceSID != "" {
		endpoint := fmt.Sprintf("https://verify.twilio.com/v2/Services/%s/VerificationCheck", url.PathEscape(o.serviceSID))
		form := url.Values{}
		form.Set("To", phone)
		form.Set("Code", code)
		req, err := http.NewRequest(http.MethodPost, endpoint, strings.NewReader(form.Encode()))
		if err != nil {
			return false
		}
		req.SetBasicAuth(o.accountSID, o.authToken)
		req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
		resp, err := o.httpClient.Do(req)
		if err != nil {
			return false
		}
		defer resp.Body.Close()
		return resp.StatusCode >= 200 && resp.StatusCode < 300
	}

	o.mu.Lock()
	defer o.mu.Unlock()
	key := HashPhone(phone)
	entry, ok := o.localCodes[key]
	if !ok {
		return false
	}
	if time.Now().After(entry.expiresAt) || entry.attempts >= 5 {
		delete(o.localCodes, key)
		return false
	}
	entry.attempts++
	if code == entry.code {
		delete(o.localCodes, key)
		return true
	}
	o.localCodes[key] = entry
	return false
}
