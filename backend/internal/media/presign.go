package media

import (
	"crypto/hmac"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"sort"
	"strings"
	"time"

	"github.com/blik-app/blik/backend/internal/models"
	"github.com/golang-jwt/jwt/v5"
)

type Presigner struct {
	Endpoint       string
	PublicEndpoint string
	Bucket         string
	Region         string
	AccessKey      string
	SecretKey      string
}

func (p *Presigner) PresignPutAndGet(objectKey string, ttl time.Duration) (string, string) {
	uploadURL := p.presign("PUT", objectKey, ttl)
	downloadURL := p.presign("GET", objectKey, ttl)
	return uploadURL, downloadURL
}

func (p *Presigner) presign(method, objectKey string, ttl time.Duration) string {
	base := strings.TrimRight(p.PublicEndpoint, "/")
	u, err := url.Parse(base)
	if err != nil {
		return fmt.Sprintf("%s/%s/%s", base, p.Bucket, objectKey)
	}
	now := time.Now().UTC()
	amzDate := now.Format("20060102T150405Z")
	dateStamp := now.Format("20060102")
	credentialScope := fmt.Sprintf("%s/%s/s3/aws4_request", dateStamp, p.Region)

	canonicalURI := fmt.Sprintf("/%s/%s", p.Bucket, strings.TrimLeft(objectKey, "/"))
	q := url.Values{}
	q.Set("X-Amz-Algorithm", "AWS4-HMAC-SHA256")
	q.Set("X-Amz-Credential", fmt.Sprintf("%s/%s", p.AccessKey, credentialScope))
	q.Set("X-Amz-Date", amzDate)
	q.Set("X-Amz-Expires", fmt.Sprintf("%d", int(ttl.Seconds())))
	q.Set("X-Amz-SignedHeaders", "host")

	keys := make([]string, 0, len(q))
	for k := range q {
		keys = append(keys, k)
	}
	sort.Strings(keys)
	var queryParts []string
	for _, k := range keys {
		queryParts = append(queryParts, url.QueryEscape(k)+"="+url.QueryEscape(q.Get(k)))
	}
	canonicalQuery := strings.Join(queryParts, "&")
	canonicalHeaders := fmt.Sprintf("host:%s\n", u.Host)
	canonicalRequest := fmt.Sprintf("%s\n%s\n%s\n%s\nhost\nUNSIGNED-PAYLOAD",
		method, canonicalURI, canonicalQuery, canonicalHeaders)

	reqHash := sha256.Sum256([]byte(canonicalRequest))
	stringToSign := fmt.Sprintf("AWS4-HMAC-SHA256\n%s\n%s\n%s",
		amzDate, credentialScope, hex.EncodeToString(reqHash[:]))

	kDate := hmacSHA256([]byte("AWS4"+p.SecretKey), []byte(dateStamp))
	kRegion := hmacSHA256(kDate, []byte(p.Region))
	kService := hmacSHA256(kRegion, []byte("s3"))
	kSigning := hmacSHA256(kService, []byte("aws4_request"))
	sig := hex.EncodeToString(hmacSHA256(kSigning, []byte(stringToSign)))

	return fmt.Sprintf("%s://%s%s?%s&X-Amz-Signature=%s",
		u.Scheme, u.Host, canonicalURI, canonicalQuery, sig)
}

func hmacSHA256(key, data []byte) []byte {
	mac := hmac.New(sha256.New, key)
	_, _ = mac.Write(data)
	return mac.Sum(nil)
}

type LiveKitClaims struct {
	Video struct {
		RoomJoin bool   `json:"roomJoin"`
		Room     string `json:"room"`
	} `json:"video"`
	jwt.RegisteredClaims
}

func GenerateLiveKitToken(apiKey, apiSecret, identity, roomName string) (string, error) {
	now := time.Now().UTC()
	claims := LiveKitClaims{
		RegisteredClaims: jwt.RegisteredClaims{
			Issuer:    apiKey,
			Subject:   identity,
			IssuedAt:  jwt.NewNumericDate(now),
			NotBefore: jwt.NewNumericDate(now),
			ExpiresAt: jwt.NewNumericDate(now.Add(2 * time.Hour)),
		},
	}
	claims.Video.RoomJoin = true
	claims.Video.Room = roomName
	tok := jwt.NewWithClaims(jwt.SigningMethodHS256, claims)
	return tok.SignedString([]byte(apiSecret))
}

type tenorAPIResponse struct {
	Results []struct {
		ID                 string `json:"id"`
		ContentDescription string `json:"content_description"`
		MediaFormats       map[string]struct {
			URL string `json:"url"`
		} `json:"media_formats"`
	} `json:"results"`
}

func SearchTenorGIFs(apiKey, query string) ([]models.GifResultDto, error) {
	if strings.TrimSpace(apiKey) == "" {
		return []models.GifResultDto{
			{ID: "gif_pulse", Title: "Turquoise Pulse", PreviewURL: "https://blik.app/assets/gifs/pulse.gif", Mp4URL: "https://blik.app/assets/gifs/pulse.mp4"},
			{ID: "gif_hi", Title: "Blik Wave", PreviewURL: "https://blik.app/assets/gifs/wave.gif", Mp4URL: "https://blik.app/assets/gifs/wave.mp4"},
			{ID: "gif_lock", Title: "Encrypted Lock", PreviewURL: "https://blik.app/assets/gifs/lock.gif", Mp4URL: "https://blik.app/assets/gifs/lock.mp4"},
		}, nil
	}

	u := fmt.Sprintf(
		"https://tenor.googleapis.com/v2/search?q=%s&key=%s&limit=20&media_filter=tinygif,mp4",
		url.QueryEscape(query),
		url.QueryEscape(apiKey),
	)
	client := &http.Client{Timeout: 6 * time.Second}
	resp, err := client.Get(u)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	if err != nil {
		return nil, err
	}
	var parsed tenorAPIResponse
	if err := json.Unmarshal(body, &parsed); err != nil {
		return nil, err
	}
	out := make([]models.GifResultDto, 0, len(parsed.Results))
	for _, item := range parsed.Results {
		preview := item.MediaFormats["tinygif"].URL
		mp4 := item.MediaFormats["mp4"].URL
		if preview == "" {
			preview = mp4
		}
		out = append(out, models.GifResultDto{
			ID:         item.ID,
			Title:      item.ContentDescription,
			PreviewURL: preview,
			Mp4URL:     mp4,
		})
	}
	return out, nil
}
