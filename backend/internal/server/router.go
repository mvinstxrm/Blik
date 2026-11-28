package server

import (
	"context"
	"encoding/json"
	"net/http"
	"strconv"
	"strings"
	"time"

	"github.com/blik-app/blik/backend/internal/auth"
	"github.com/blik-app/blik/backend/internal/config"
	"github.com/blik-app/blik/backend/internal/media"
	"github.com/blik-app/blik/backend/internal/middleware"
	"github.com/blik-app/blik/backend/internal/models"
	"github.com/blik-app/blik/backend/internal/store"
	"github.com/blik-app/blik/backend/internal/ws"
	"github.com/google/uuid"
)

type Server struct {
	cfg       config.Config
	store     store.Store
	tm        *auth.TokenManager
	otp       auth.OTPProvider
	limiter   *middleware.RateLimiter
	presigner *media.Presigner
	hub       *ws.Hub
}

func New(cfg config.Config, st store.Store, tm *auth.TokenManager, otp auth.OTPProvider, lim *middleware.RateLimiter) *Server {
	s := &Server{
		cfg:     cfg,
		store:   st,
		tm:      tm,
		otp:     otp,
		limiter: lim,
		presigner: &media.Presigner{
			Endpoint:       cfg.S3Endpoint,
			PublicEndpoint: cfg.S3PublicEndpoint,
			Bucket:         cfg.S3Bucket,
			Region:         cfg.S3Region,
			AccessKey:      cfg.S3AccessKey,
			SecretKey:      cfg.S3SecretKey,
		},
	}
	s.hub = ws.NewHub(tm, func(bid string) bool {
		return st.IsBidAvailable(context.Background(), bid)
	})
	return s
}

func (s *Server) Handler() http.Handler {
	mux := http.NewServeMux()

	mux.HandleFunc("GET /healthz", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, http.StatusOK, map[string]string{"status": "ok", "service": "blik-server"})
	})

	// Public /auth/* routes (no Bearer required; rate limited)
	mux.HandleFunc("POST /v1/auth/request-otp", s.handleRequestOtp)
	mux.HandleFunc("POST /v1/auth/verify-otp", s.handleVerifyOtp)
	mux.HandleFunc("POST /v1/auth/lookup", s.handleLookupPhone)
	mux.HandleFunc("POST /v1/auth/register", s.handleRegister)
	mux.HandleFunc("POST /v1/auth/refresh", s.handleRefresh)

	// WebSocket realtime hub
	mux.HandleFunc("GET /ws", s.hub.ServeWS)

	// Authenticated routes
	authed := http.NewServeMux()
	authed.HandleFunc("POST /v1/auth/logout", s.handleLogout)
	authed.HandleFunc("DELETE /v1/auth/account", s.handleDeleteAccount)

	authed.HandleFunc("GET /v1/users/me", s.handleGetMe)
	authed.HandleFunc("PATCH /v1/users/me", s.handlePatchMe)
	authed.HandleFunc("GET /v1/users/search", s.handleSearchUsers)
	authed.HandleFunc("GET /v1/users/{bID}", s.handleGetByBid)
	authed.HandleFunc("GET /v1/users/me/sessions", s.handleListSessions)
	authed.HandleFunc("DELETE /v1/users/me/sessions/{id}", s.handleRevokeSession)
	authed.HandleFunc("POST /v1/users/me/avatar", s.handlePresignMedia)

	authed.HandleFunc("GET /v1/chats", s.handleListChats)
	authed.HandleFunc("POST /v1/chats", s.handleCreateChat)
	authed.HandleFunc("GET /v1/chats/{id}/messages", s.handleListMessages)
	authed.HandleFunc("POST /v1/chats/{id}/messages", s.handleSendMessage)
	authed.HandleFunc("PATCH /v1/messages/{id}/state", s.handleUpdateMessageState)
	authed.HandleFunc("DELETE /v1/messages/{id}", s.handleDeleteMessage)
	authed.HandleFunc("POST /v1/messages/{id}/blink", s.handleToggleBlink)

	authed.HandleFunc("POST /v1/media/presign", s.handlePresignMedia)
	authed.HandleFunc("POST /v1/media/{id}/finalize", s.handleFinalizeMedia)

	authed.HandleFunc("POST /v1/calls/initiate", s.handleInitiateCall)
	authed.HandleFunc("POST /v1/calls/{id}/accept", s.handleCallTransition("call.accepted"))
	authed.HandleFunc("POST /v1/calls/{id}/decline", s.handleCallTransition("call.ended"))
	authed.HandleFunc("POST /v1/calls/{id}/end", s.handleCallTransition("call.ended"))

	authed.HandleFunc("GET /v1/stickers/packs", s.handleStickerPacks)
	authed.HandleFunc("GET /v1/gif/search", s.handleSearchGifs)
	authed.HandleFunc("GET /v1/moments/feed", s.handleListMoments)
	authed.HandleFunc("POST /v1/moments", s.handleCreateMoment)

	mux.Handle("/v1/", middleware.RequireAuth(s.tm, authed))
	return mux
}

func (s *Server) handleRequestOtp(w http.ResponseWriter, r *http.Request) {
	var req models.RequestOtpRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil || strings.TrimSpace(req.Phone) == "" {
		http.Error(w, `{"error":"invalid_phone"}`, http.StatusBadRequest)
		return
	}
	// Rate limits: 3 per 10 min per phone; 10 per hour per IP
	phoneKey := "otp:phone:" + auth.HashPhone(req.Phone)
	if ok, retry := s.limiter.Allow(r.Context(), phoneKey, 3, 10*time.Minute); !ok {
		middleware.WriteRateLimitExceeded(w, retry)
		return
	}
	ipKey := "otp:ip:" + middleware.ClientIP(r)
	if ok, retry := s.limiter.Allow(r.Context(), ipKey, 10, time.Hour); !ok {
		middleware.WriteRateLimitExceeded(w, retry)
		return
	}
	if err := s.otp.SendOTP(req.Phone); err != nil {
		http.Error(w, `{"error":"otp_delivery_failed"}`, http.StatusBadGateway)
		return
	}
	writeJSON(w, http.StatusOK, models.RequestOtpResponse{
		Sent:              true,
		RetryAfterSeconds: 30,
		TTLSeconds:        300,
	})
}

func (s *Server) handleVerifyOtp(w http.ResponseWriter, r *http.Request) {
	var req models.VerifyOtpRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		http.Error(w, `{"error":"invalid_request"}`, http.StatusBadRequest)
		return
	}
	if !s.otp.VerifyOTP(req.Phone, req.Code) {
		http.Error(w, `{"error":"invalid_otp"}`, http.StatusUnauthorized)
		return
	}
	phoneHash := auth.HashPhone(req.Phone)
	exists, uid, _ := s.store.PhoneExists(r.Context(), phoneHash)
	if !exists {
		uid = "pending:" + phoneHash[:16]
	}
	refreshRaw, _ := auth.NewOpaqueRefreshToken()
	sid := uuid.NewString()
	if exists {
		if createdSid, err := s.store.CreateSession(r.Context(), uid, req.InstallID, auth.HashToken(refreshRaw)); err == nil {
			sid = createdSid
		}
	}
	access, err := s.tm.IssueAccessToken(uid, sid)
	if err != nil {
		http.Error(w, `{"error":"token_issue_failed"}`, http.StatusInternalServerError)
		return
	}
	writeJSON(w, http.StatusOK, models.VerifyOtpResponse{
		Verified:      true,
		AccessToken:   access,
		RefreshToken:  refreshRaw,
		SessionID:     sid,
		AccountExists: exists,
	})
}

func (s *Server) handleLookupPhone(w http.ResponseWriter, r *http.Request) {
	var req models.LookupPhoneRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		http.Error(w, `{"error":"invalid_request"}`, http.StatusBadRequest)
		return
	}
	exists, _, _ := s.store.PhoneExists(r.Context(), auth.HashPhone(req.Phone))
	writeJSON(w, http.StatusOK, models.LookupPhoneResponse{Exists: exists})
}

func (s *Server) handleRegister(w http.ResponseWriter, r *http.Request) {
	var req models.RegisterRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		http.Error(w, `{"error":"invalid_request"}`, http.StatusBadRequest)
		return
	}
	phoneHash := auth.HashPhone(req.Phone)
	user, err := s.store.RegisterUser(r.Context(), phoneHash, req)
	if err != nil {
		status := http.StatusBadRequest
		if err == store.ErrConflict {
			status = http.StatusConflict
		}
		http.Error(w, `{"error":"`+err.Error()+`"}`, status)
		return
	}
	refreshRaw, _ := auth.NewOpaqueRefreshToken()
	sid, _ := s.store.CreateSession(r.Context(), user.ID, "android", auth.HashToken(refreshRaw))
	access, _ := s.tm.IssueAccessToken(user.ID, sid)
	writeJSON(w, http.StatusCreated, models.RegisterResponse{
		User:         user,
		AccessToken:  access,
		RefreshToken: refreshRaw,
	})
}

func (s *Server) handleRefresh(w http.ResponseWriter, r *http.Request) {
	var req models.RefreshRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil || req.RefreshToken == "" {
		http.Error(w, `{"error":"invalid_refresh_token"}`, http.StatusBadRequest)
		return
	}
	newRefresh, _ := auth.NewOpaqueRefreshToken()
	uid, sid, err := s.store.RotateSession(r.Context(), auth.HashToken(req.RefreshToken), auth.HashToken(newRefresh))
	if err != nil {
		http.Error(w, `{"error":"session_revoked"}`, http.StatusUnauthorized)
		return
	}
	access, _ := s.tm.IssueAccessToken(uid, sid)
	writeJSON(w, http.StatusOK, models.RefreshResponse{
		AccessToken:  access,
		RefreshToken: newRefresh,
	})
}

func (s *Server) handleLogout(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	sid := r.Context().Value(middleware.SessionIDKey).(string)
	_ = s.store.RevokeSession(r.Context(), uid, sid)
	w.WriteHeader(http.StatusNoContent)
}

func (s *Server) handleDeleteAccount(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	if err := s.store.DeleteUser(r.Context(), uid); err != nil {
		http.Error(w, `{"error":"delete_failed"}`, http.StatusInternalServerError)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

func (s *Server) handleGetMe(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	u, err := s.store.GetUserByID(r.Context(), uid)
	if err != nil {
		http.Error(w, `{"error":"not_found"}`, http.StatusNotFound)
		return
	}
	writeJSON(w, http.StatusOK, u)
}

func (s *Server) handlePatchMe(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	var req models.PatchMeRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		http.Error(w, `{"error":"invalid_request"}`, http.StatusBadRequest)
		return
	}
	u, err := s.store.PatchUser(r.Context(), uid, req)
	if err != nil {
		http.Error(w, `{"error":"update_failed"}`, http.StatusBadRequest)
		return
	}
	writeJSON(w, http.StatusOK, u)
}

func (s *Server) handleSearchUsers(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	q := r.URL.Query().Get("q")
	users, err := s.store.SearchUsers(r.Context(), q, uid)
	if err != nil {
		http.Error(w, `{"error":"search_failed"}`, http.StatusInternalServerError)
		return
	}
	writeJSON(w, http.StatusOK, users)
}

func (s *Server) handleGetByBid(w http.ResponseWriter, r *http.Request) {
	bid := r.PathValue("bID")
	u, err := s.store.GetUserByBid(r.Context(), bid)
	if err != nil {
		http.Error(w, `{"error":"not_found"}`, http.StatusNotFound)
		return
	}
	writeJSON(w, http.StatusOK, u)
}

func (s *Server) handleListSessions(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	sid := r.Context().Value(middleware.SessionIDKey).(string)
	list, _ := s.store.ListSessions(r.Context(), uid, sid)
	writeJSON(w, http.StatusOK, list)
}

func (s *Server) handleRevokeSession(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	sid := r.PathValue("id")
	_ = s.store.RevokeSession(r.Context(), uid, sid)
	w.WriteHeader(http.StatusNoContent)
}

func (s *Server) handleListChats(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	chats, _ := s.store.ListChats(r.Context(), uid)
	writeJSON(w, http.StatusOK, chats)
}

func (s *Server) handleCreateChat(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	var req models.CreateChatRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		http.Error(w, `{"error":"invalid_request"}`, http.StatusBadRequest)
		return
	}
	chat, _ := s.store.CreateOrGetChat(r.Context(), uid, req.RecipientID)
	writeJSON(w, http.StatusCreated, chat)
}

func (s *Server) handleListMessages(w http.ResponseWriter, r *http.Request) {
	cid := r.PathValue("id")
	before := r.URL.Query().Get("before")
	limit, _ := strconv.Atoi(r.URL.Query().Get("limit"))
	if limit <= 0 || limit > 100 {
		limit = 50
	}
	msgs, _ := s.store.ListMessages(r.Context(), cid, before, limit)
	writeJSON(w, http.StatusOK, msgs)
}

func (s *Server) handleSendMessage(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	cid := r.PathValue("id")
	var req models.SendMessageRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		http.Error(w, `{"error":"invalid_envelope"}`, http.StatusBadRequest)
		return
	}
	saved, err := s.store.SaveMessage(r.Context(), uid, cid, req.Envelope)
	if err != nil {
		http.Error(w, `{"error":"save_failed"}`, http.StatusInternalServerError)
		return
	}
	s.hub.BroadcastToUser(saved.RecipientID, models.WsEventDto{
		Type:             "message.new",
		ChatID:           &cid,
		MessageID:        &saved.ID,
		SenderID:         &uid,
		Payload:          &saved.Ciphertext,
		TimestampEpochMs: time.Now().UnixMilli(),
	})
	writeJSON(w, http.StatusCreated, saved)
}

func (s *Server) handleUpdateMessageState(w http.ResponseWriter, r *http.Request) {
	mid := r.PathValue("id")
	var req models.UpdateMessageStateRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		http.Error(w, `{"error":"invalid_state"}`, http.StatusBadRequest)
		return
	}
	_ = s.store.UpdateMessageState(r.Context(), mid, req.State)
	w.WriteHeader(http.StatusNoContent)
}

func (s *Server) handleDeleteMessage(w http.ResponseWriter, r *http.Request) {
	mid := r.PathValue("id")
	_ = s.store.DeleteMessage(r.Context(), mid)
	w.WriteHeader(http.StatusNoContent)
}

func (s *Server) handleToggleBlink(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	mid := r.PathValue("id")
	count, _ := s.store.ToggleBlink(r.Context(), mid, uid)
	writeJSON(w, http.StatusOK, map[string]any{"messageId": mid, "blinkCount": count})
}

func (s *Server) handlePresignMedia(w http.ResponseWriter, r *http.Request) {
	var req models.PresignMediaRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil || req.Size <= 0 || req.Size > 104857600 {
		http.Error(w, `{"error":"invalid_media_size"}`, http.StatusBadRequest)
		return
	}
	mediaID := uuid.NewString()
	objectKey := req.Purpose + "/" + mediaID + ".enc"
	upURL, downURL := s.presigner.PresignPutAndGet(objectKey, 15*time.Minute)
	writeJSON(w, http.StatusOK, models.PresignMediaResponse{
		MediaID:     mediaID,
		UploadURL:   upURL,
		DownloadURL: downURL,
	})
}

func (s *Server) handleFinalizeMedia(w http.ResponseWriter, _ *http.Request) {
	w.WriteHeader(http.StatusNoContent)
}

func (s *Server) handleInitiateCall(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	var req models.InitiateCallRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		http.Error(w, `{"error":"invalid_call_request"}`, http.StatusBadRequest)
		return
	}
	callID := uuid.NewString()
	roomName := "blik-call-" + callID[:8]
	callerTok, _ := media.GenerateLiveKitToken(s.cfg.LiveKitAPIKey, s.cfg.LiveKitAPISecret, uid, roomName)
	calleeTok, _ := media.GenerateLiveKitToken(s.cfg.LiveKitAPIKey, s.cfg.LiveKitAPISecret, req.CalleeID, roomName)
	s.hub.BroadcastToUser(req.CalleeID, models.WsEventDto{
		Type:             "call.incoming",
		CallID:           &callID,
		CallType:         &req.Type,
		SenderID:         &uid,
		RoomName:         &roomName,
		RoomToken:        &calleeTok,
		TimestampEpochMs: time.Now().UnixMilli(),
	})
	writeJSON(w, http.StatusCreated, models.InitiateCallResponse{
		CallID:     callID,
		RoomName:   roomName,
		RoomToken:  callerTok,
		LivekitURL: s.cfg.LiveKitURL,
	})
}

func (s *Server) handleCallTransition(eventType string) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		callID := r.PathValue("id")
		uid := r.Context().Value(middleware.UserIDKey).(string)
		s.hub.BroadcastToUser(uid, models.WsEventDto{
			Type:             eventType,
			CallID:           &callID,
			TimestampEpochMs: time.Now().UnixMilli(),
		})
		w.WriteHeader(http.StatusNoContent)
	}
}

func (s *Server) handleStickerPacks(w http.ResponseWriter, r *http.Request) {
	packs, _ := s.store.ListStickerPacks(r.Context())
	writeJSON(w, http.StatusOK, packs)
}

func (s *Server) handleSearchGifs(w http.ResponseWriter, r *http.Request) {
	q := r.URL.Query().Get("q")
	gifs, err := media.SearchTenorGIFs(s.cfg.TenorAPIKey, q)
	if err != nil {
		http.Error(w, `{"error":"gif_search_failed"}`, http.StatusBadGateway)
		return
	}
	writeJSON(w, http.StatusOK, gifs)
}

func (s *Server) handleListMoments(w http.ResponseWriter, r *http.Request) {
	list, _ := s.store.ListMoments(r.Context())
	writeJSON(w, http.StatusOK, list)
}

func (s *Server) handleCreateMoment(w http.ResponseWriter, r *http.Request) {
	uid := r.Context().Value(middleware.UserIDKey).(string)
	var req models.CreateMomentRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		http.Error(w, `{"error":"invalid_moment"}`, http.StatusBadRequest)
		return
	}
	mo, _ := s.store.CreateMoment(r.Context(), uid, req)
	s.hub.BroadcastToUser(uid, models.WsEventDto{
		Type:             "moment.new",
		SenderID:         &uid,
		TimestampEpochMs: time.Now().UnixMilli(),
	})
	writeJSON(w, http.StatusCreated, mo)
}

func writeJSON(w http.ResponseWriter, status int, payload any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(payload)
}
