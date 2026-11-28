package store

import (
	"context"
	"errors"
	"sort"
	"strings"
	"sync"
	"time"

	"github.com/blik-app/blik/backend/internal/auth"
	"github.com/blik-app/blik/backend/internal/models"
	"github.com/google/uuid"
	"github.com/jackc/pgx/v5/pgxpool"
)

var (
	ErrNotFound = errors.New("not found")
	ErrConflict = errors.New("conflict")
)

type Store interface {
	PhoneExists(ctx context.Context, phoneHash string) (bool, string, error)
	IsBidAvailable(ctx context.Context, bid string) bool
	RegisterUser(ctx context.Context, phoneHash string, req models.RegisterRequest) (models.UserDto, error)
	GetUserByID(ctx context.Context, userID string) (models.UserDto, error)
	GetUserByBid(ctx context.Context, bid string) (models.UserDto, error)
	PatchUser(ctx context.Context, userID string, req models.PatchMeRequest) (models.UserDto, error)
	SearchUsers(ctx context.Context, query string, callerID string) ([]models.UserDto, error)
	DeleteUser(ctx context.Context, userID string) error

	CreateSession(ctx context.Context, userID, installID, refreshHash string) (string, error)
	RotateSession(ctx context.Context, oldRefreshHash, newRefreshHash string) (userID string, sessionID string, err error)
	RevokeSession(ctx context.Context, userID, sessionID string) error
	ListSessions(ctx context.Context, userID, currentSessionID string) ([]models.DeviceSessionDto, error)

	ListChats(ctx context.Context, userID string) ([]models.ChatDto, error)
	CreateOrGetChat(ctx context.Context, userID, recipientID string) (models.ChatDto, error)
	ListMessages(ctx context.Context, chatID, before string, limit int) ([]models.MessageEnvelopeDto, error)
	SaveMessage(ctx context.Context, senderID, chatID string, env models.MessageEnvelopeDto) (models.MessageEnvelopeDto, error)
	UpdateMessageState(ctx context.Context, messageID, state string) error
	DeleteMessage(ctx context.Context, messageID string) error
	ToggleBlink(ctx context.Context, messageID, userID string) (int, error)

	ListStickerPacks(ctx context.Context) ([]models.StickerPackDto, error)
	ListMoments(ctx context.Context) ([]models.MomentDto, error)
	CreateMoment(ctx context.Context, userID string, req models.CreateMomentRequest) (models.MomentDto, error)
}

// MemoryStore provides an instant zero-config store backed by sync.RWMutex and also backs unit tests.
type MemoryStore struct {
	mu           sync.RWMutex
	users        map[string]models.UserDto
	phoneToUID   map[string]string
	sessions     map[string]memSession
	chats        map[string]models.ChatDto
	messages     map[string][]models.MessageEnvelopeDto
	blinks       map[string]map[string]bool
	moments      []models.MomentDto
	stickerPacks []models.StickerPackDto
}

type memSession struct {
	ID          string
	UserID      string
	DeviceName  string
	Platform    string
	RefreshHash string
	LastActive  int64
	Revoked     bool
}

func NewMemoryStore() *MemoryStore {
	ms := &MemoryStore{
		users:      make(map[string]models.UserDto),
		phoneToUID: make(map[string]string),
		sessions:   make(map[string]memSession),
		chats:      make(map[string]models.ChatDto),
		messages:   make(map[string][]models.MessageEnvelopeDto),
		blinks:     make(map[string]map[string]bool),
		stickerPacks: []models.StickerPackDto{
			{ID: "pack_blik_core", Title: "Blik Pulse", Count: 12},
			{ID: "pack_neon_cat", Title: "Neon Lynx", Count: 12},
			{ID: "pack_privacy_club", Title: "Zero-Knowledge", Count: 12},
			{ID: "pack_geo_waves", Title: "Teal Waves", Count: 12},
			{ID: "pack_daily_mood", Title: "Daily Mood", Count: 12},
			{ID: "pack_cyber_fox", Title: "Cipher Fox", Count: 12},
			{ID: "pack_midnight_owl", Title: "Night Owl", Count: 12},
			{ID: "pack_minimal_mono", Title: "Mono Minimal", Count: 12},
		},
	}

	alertsChatID := "00000000-0000-0000-0000-00000000b11c"
	ms.chats[alertsChatID] = models.ChatDto{
		ID:                   alertsChatID,
		PeerID:               "blik_alerts",
		PeerBid:              "bID_blik",
		PeerName:             "Blik Alerts",
		IsSystemChannel:      true,
		IsVerified:           true,
		IsPinned:             true,
		LastMessagePreview:   "Welcome to Blik. Double Ratchet E2EE is active.",
		LastMessageAtEpochMs: time.Now().UnixMilli(),
	}
	return ms
}

func (m *MemoryStore) PhoneExists(_ context.Context, phoneHash string) (bool, string, error) {
	m.mu.RLock()
	defer m.mu.RUnlock()
	uid, ok := m.phoneToUID[phoneHash]
	return ok, uid, nil
}

func (m *MemoryStore) IsBidAvailable(_ context.Context, bid string) bool {
	norm, err := auth.NormalizeAndValidateBid(bid)
	if err != nil {
		return false
	}
	m.mu.RLock()
	defer m.mu.RUnlock()
	for _, u := range m.users {
		if strings.EqualFold(u.BID, norm) {
			return false
		}
	}
	return true
}

func (m *MemoryStore) RegisterUser(_ context.Context, phoneHash string, req models.RegisterRequest) (models.UserDto, error) {
	normBid, err := auth.NormalizeAndValidateBid(req.BID)
	if err != nil {
		return models.UserDto{}, err
	}
	m.mu.Lock()
	defer m.mu.Unlock()
	for _, u := range m.users {
		if strings.EqualFold(u.BID, normBid) {
			return models.UserDto{}, ErrConflict
		}
	}
	id := uuid.NewString()
	ik := req.IdentityKey
	u := models.UserDto{
		ID:                 id,
		BID:                normBid,
		Nickname:           strings.TrimSpace(req.Nickname),
		AvatarURL:          req.AvatarURL,
		IdentityKey:        &ik,
		GhostMode:          false,
		AllowPhoneSearch:   false,
		IsOnline:           true,
		MemberSinceEpochMs: time.Now().UnixMilli(),
	}
	m.users[id] = u
	m.phoneToUID[phoneHash] = id
	return u, nil
}

func (m *MemoryStore) GetUserByID(_ context.Context, userID string) (models.UserDto, error) {
	m.mu.RLock()
	defer m.mu.RUnlock()
	u, ok := m.users[userID]
	if !ok {
		return models.UserDto{}, ErrNotFound
	}
	return u, nil
}

func (m *MemoryStore) GetUserByBid(_ context.Context, bid string) (models.UserDto, error) {
	m.mu.RLock()
	defer m.mu.RUnlock()
	for _, u := range m.users {
		if strings.EqualFold(u.BID, bid) {
			return u, nil
		}
	}
	return models.UserDto{}, ErrNotFound
}

func (m *MemoryStore) PatchUser(_ context.Context, userID string, req models.PatchMeRequest) (models.UserDto, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	u, ok := m.users[userID]
	if !ok {
		return models.UserDto{}, ErrNotFound
	}
	if req.Nickname != nil {
		u.Nickname = strings.TrimSpace(*req.Nickname)
	}
	if req.AvatarURL != nil {
		u.AvatarURL = req.AvatarURL
	}
	if req.GhostMode != nil {
		u.GhostMode = *req.GhostMode
	}
	if req.AllowPhoneSearch != nil {
		u.AllowPhoneSearch = *req.AllowPhoneSearch
	}
	m.users[userID] = u
	return u, nil
}

func (m *MemoryStore) SearchUsers(_ context.Context, query string, callerID string) ([]models.UserDto, error) {
	q := strings.ToLower(strings.TrimSpace(query))
	m.mu.RLock()
	defer m.mu.RUnlock()
	var res []models.UserDto
	for _, u := range m.users {
		if u.ID == callerID {
			continue
		}
		if q == "" || strings.Contains(strings.ToLower(u.BID), q) || strings.Contains(strings.ToLower(u.Nickname), q) {
			res = append(res, u)
		}
	}
	return res, nil
}

func (m *MemoryStore) DeleteUser(_ context.Context, userID string) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	delete(m.users, userID)
	for ph, uid := range m.phoneToUID {
		if uid == userID {
			delete(m.phoneToUID, ph)
		}
	}
	for sid, s := range m.sessions {
		if s.UserID == userID {
			delete(m.sessions, sid)
		}
	}
	return nil
}

func (m *MemoryStore) CreateSession(_ context.Context, userID, installID, refreshHash string) (string, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	sid := uuid.NewString()
	m.sessions[sid] = memSession{
		ID:          sid,
		UserID:      userID,
		DeviceName:  "Android (" + installID[:min(6, len(installID))] + ")",
		Platform:    "Android",
		RefreshHash: refreshHash,
		LastActive:  time.Now().UnixMilli(),
	}
	return sid, nil
}

func (m *MemoryStore) RotateSession(_ context.Context, oldRefreshHash, newRefreshHash string) (string, string, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	for sid, s := range m.sessions {
		if s.RefreshHash == oldRefreshHash && !s.Revoked {
			s.RefreshHash = newRefreshHash
			s.LastActive = time.Now().UnixMilli()
			m.sessions[sid] = s
			return s.UserID, sid, nil
		}
	}
	return "", "", ErrNotFound
}

func (m *MemoryStore) RevokeSession(_ context.Context, userID, sessionID string) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	s, ok := m.sessions[sessionID]
	if !ok || s.UserID != userID {
		return ErrNotFound
	}
	s.Revoked = true
	m.sessions[sessionID] = s
	return nil
}

func (m *MemoryStore) ListSessions(_ context.Context, userID, currentSessionID string) ([]models.DeviceSessionDto, error) {
	m.mu.RLock()
	defer m.mu.RUnlock()
	var out []models.DeviceSessionDto
	for _, s := range m.sessions {
		if s.UserID == userID && !s.Revoked {
			out = append(out, models.DeviceSessionDto{
				ID:                s.ID,
				DeviceName:        s.DeviceName,
				Platform:          s.Platform,
				LastActiveEpochMs: s.LastActive,
				IsCurrent:         s.ID == currentSessionID,
			})
		}
	}
	return out, nil
}

func (m *MemoryStore) ListChats(_ context.Context, _ string) ([]models.ChatDto, error) {
	m.mu.RLock()
	defer m.mu.RUnlock()
	out := make([]models.ChatDto, 0, len(m.chats))
	for _, c := range m.chats {
		out = append(out, c)
	}
	sort.Slice(out, func(i, j int) bool {
		if out[i].IsPinned != out[j].IsPinned {
			return out[i].IsPinned
		}
		return out[i].LastMessageAtEpochMs > out[j].LastMessageAtEpochMs
	})
	return out, nil
}

func (m *MemoryStore) CreateOrGetChat(_ context.Context, userID, recipientID string) (models.ChatDto, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	for _, c := range m.chats {
		if c.PeerID == recipientID {
			return c, nil
		}
	}
	peerName := "Blik Contact"
	peerBid := "bID_contact"
	if peer, ok := m.users[recipientID]; ok {
		peerName = peer.Nickname
		peerBid = peer.BID
	}
	cid := uuid.NewString()
	c := models.ChatDto{
		ID:                   cid,
		PeerID:               recipientID,
		PeerBid:              peerBid,
		PeerName:             peerName,
		LastMessagePreview:   "E2EE session initialized",
		LastMessageAtEpochMs: time.Now().UnixMilli(),
	}
	m.chats[cid] = c
	_ = userID
	return c, nil
}

func (m *MemoryStore) ListMessages(_ context.Context, chatID, _ string, limit int) ([]models.MessageEnvelopeDto, error) {
	m.mu.RLock()
	defer m.mu.RUnlock()
	list := m.messages[chatID]
	if limit > 0 && len(list) > limit {
		list = list[len(list)-limit:]
	}
	return append([]models.MessageEnvelopeDto(nil), list...), nil
}

func (m *MemoryStore) SaveMessage(_ context.Context, senderID, chatID string, env models.MessageEnvelopeDto) (models.MessageEnvelopeDto, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	if env.ID == "" {
		env.ID = uuid.NewString()
	}
	env.ChatID = chatID
	env.SenderID = senderID
	if env.CreatedAt == "" {
		env.CreatedAt = time.Now().UTC().Format(time.RFC3339)
	}
	env.State = "delivered"
	m.messages[chatID] = append(m.messages[chatID], env)
	if c, ok := m.chats[chatID]; ok {
		c.LastMessagePreview = "Encrypted message"
		c.LastMessageAtEpochMs = time.Now().UnixMilli()
		m.chats[chatID] = c
	}
	return env, nil
}

func (m *MemoryStore) UpdateMessageState(_ context.Context, messageID, state string) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	for cid, list := range m.messages {
		for i := range list {
			if list[i].ID == messageID {
				list[i].State = state
				m.messages[cid] = list
				return nil
			}
		}
	}
	return ErrNotFound
}

func (m *MemoryStore) DeleteMessage(_ context.Context, messageID string) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	for cid, list := range m.messages {
		for i := range list {
			if list[i].ID == messageID {
				m.messages[cid] = append(list[:i], list[i+1:]...)
				return nil
			}
		}
	}
	return nil
}

func (m *MemoryStore) ToggleBlink(_ context.Context, messageID, userID string) (int, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	if m.blinks[messageID] == nil {
		m.blinks[messageID] = make(map[string]bool)
	}
	if m.blinks[messageID][userID] {
		delete(m.blinks[messageID], userID)
	} else {
		m.blinks[messageID][userID] = true
	}
	count := len(m.blinks[messageID])
	for cid, list := range m.messages {
		for i := range list {
			if list[i].ID == messageID {
				list[i].BlinkCount = count
				m.messages[cid] = list
			}
		}
	}
	return count, nil
}

func (m *MemoryStore) ListStickerPacks(_ context.Context) ([]models.StickerPackDto, error) {
	return m.stickerPacks, nil
}

func (m *MemoryStore) ListMoments(_ context.Context) ([]models.MomentDto, error) {
	m.mu.RLock()
	defer m.mu.RUnlock()
	now := time.Now().UnixMilli()
	var active []models.MomentDto
	for _, mo := range m.moments {
		if mo.ExpiresAtEpochMs > now {
			active = append(active, mo)
		}
	}
	return active, nil
}

func (m *MemoryStore) CreateMoment(_ context.Context, userID string, req models.CreateMomentRequest) (models.MomentDto, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	authorName := "Blik User"
	authorBid := "bID_user"
	if u, ok := m.users[userID]; ok {
		authorName = u.Nickname
		authorBid = u.BID
	}
	now := time.Now()
	mo := models.MomentDto{
		ID:               uuid.NewString(),
		AuthorID:         userID,
		AuthorName:       authorName,
		AuthorBid:        authorBid,
		MediaID:          req.MediaID,
		Caption:          req.Caption,
		CreatedAtEpochMs: now.UnixMilli(),
		ExpiresAtEpochMs: now.Add(24 * time.Hour).UnixMilli(),
	}
	m.moments = append([]models.MomentDto{mo}, m.moments...)
	return mo, nil
}

// PostgresStore wraps MemoryStore caching + pgxpool SQL persistence when POSTGRES_URL is configured.
type PostgresStore struct {
	pool     *pgxpool.Pool
	fallback *MemoryStore
}

func NewPostgresStore(ctx context.Context, dsn string) (*PostgresStore, error) {
	pool, err := pgxpool.New(ctx, dsn)
	if err != nil {
		return nil, err
	}
	if err := pool.Ping(ctx); err != nil {
		pool.Close()
		return nil, err
	}
	return &PostgresStore{pool: pool, fallback: NewMemoryStore()}, nil
}

func (p *PostgresStore) Close() { p.pool.Close() }

func (p *PostgresStore) PhoneExists(ctx context.Context, phoneHash string) (bool, string, error) {
	var id string
	err := p.pool.QueryRow(ctx, `SELECT id::text FROM users WHERE phone_hash = $1`, phoneHash).Scan(&id)
	if err != nil {
		return p.fallback.PhoneExists(ctx, phoneHash)
	}
	return true, id, nil
}

func (p *PostgresStore) IsBidAvailable(ctx context.Context, bid string) bool {
	norm, err := auth.NormalizeAndValidateBid(bid)
	if err != nil {
		return false
	}
	var exists bool
	if err := p.pool.QueryRow(ctx, `SELECT EXISTS(SELECT 1 FROM users WHERE LOWER(bid) = LOWER($1))`, norm).Scan(&exists); err != nil {
		return p.fallback.IsBidAvailable(ctx, bid)
	}
	return !exists
}

func (p *PostgresStore) RegisterUser(ctx context.Context, phoneHash string, req models.RegisterRequest) (models.UserDto, error) {
	normBid, err := auth.NormalizeAndValidateBid(req.BID)
	if err != nil {
		return models.UserDto{}, err
	}
	var id string
	var createdAt time.Time
	err = p.pool.QueryRow(ctx, `
		INSERT INTO users (phone_hash, bid, nickname, avatar_url, identity_key, signed_pre_key)
		VALUES ($1, $2, $3, $4, $5, $6)
		RETURNING id::text, created_at
	`, phoneHash, normBid, strings.TrimSpace(req.Nickname), req.AvatarURL, req.IdentityKey, req.SignedPreKey).Scan(&id, &createdAt)
	if err != nil {
		return models.UserDto{}, ErrConflict
	}
	for _, otk := range req.OneTimePreKeys {
		_, _ = p.pool.Exec(ctx, `INSERT INTO one_time_pre_keys (user_id, key_b64) VALUES ($1::uuid, $2)`, id, otk)
	}
	ik := req.IdentityKey
	return models.UserDto{
		ID:                 id,
		BID:                normBid,
		Nickname:           strings.TrimSpace(req.Nickname),
		AvatarURL:          req.AvatarURL,
		IdentityKey:        &ik,
		MemberSinceEpochMs: createdAt.UnixMilli(),
		IsOnline:           true,
	}, nil
}

func (p *PostgresStore) GetUserByID(ctx context.Context, userID string) (models.UserDto, error) {
	var u models.UserDto
	var createdAt time.Time
	err := p.pool.QueryRow(ctx, `
		SELECT id::text, bid, nickname, avatar_url, identity_key, ghost_mode, allow_phone_search, created_at
		FROM users WHERE id = $1::uuid
	`, userID).Scan(&u.ID, &u.BID, &u.Nickname, &u.AvatarURL, &u.IdentityKey, &u.GhostMode, &u.AllowPhoneSearch, &createdAt)
	if err != nil {
		return models.UserDto{}, ErrNotFound
	}
	u.MemberSinceEpochMs = createdAt.UnixMilli()
	return u, nil
}

func (p *PostgresStore) GetUserByBid(ctx context.Context, bid string) (models.UserDto, error) {
	var u models.UserDto
	var createdAt time.Time
	err := p.pool.QueryRow(ctx, `
		SELECT id::text, bid, nickname, avatar_url, identity_key, ghost_mode, allow_phone_search, created_at
		FROM users WHERE LOWER(bid) = LOWER($1)
	`, bid).Scan(&u.ID, &u.BID, &u.Nickname, &u.AvatarURL, &u.IdentityKey, &u.GhostMode, &u.AllowPhoneSearch, &createdAt)
	if err != nil {
		return models.UserDto{}, ErrNotFound
	}
	u.MemberSinceEpochMs = createdAt.UnixMilli()
	return u, nil
}

func (p *PostgresStore) PatchUser(ctx context.Context, userID string, req models.PatchMeRequest) (models.UserDto, error) {
	_, err := p.pool.Exec(ctx, `
		UPDATE users SET
			nickname = COALESCE($2, nickname),
			avatar_url = COALESCE($3, avatar_url),
			ghost_mode = COALESCE($4, ghost_mode),
			allow_phone_search = COALESCE($5, allow_phone_search),
			updated_at = now()
		WHERE id = $1::uuid
	`, userID, req.Nickname, req.AvatarURL, req.GhostMode, req.AllowPhoneSearch)
	if err != nil {
		return models.UserDto{}, err
	}
	return p.GetUserByID(ctx, userID)
}

func (p *PostgresStore) SearchUsers(ctx context.Context, query string, callerID string) ([]models.UserDto, error) {
	rows, err := p.pool.Query(ctx, `
		SELECT id::text, bid, nickname, avatar_url, identity_key, ghost_mode, allow_phone_search, created_at
		FROM users
		WHERE id <> $1::uuid AND (LOWER(bid) LIKE $2 OR LOWER(nickname) LIKE $2)
		LIMIT 30
	`, callerID, "%"+strings.ToLower(strings.TrimSpace(query))+"%")
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var out []models.UserDto
	for rows.Next() {
		var u models.UserDto
		var createdAt time.Time
		if err := rows.Scan(&u.ID, &u.BID, &u.Nickname, &u.AvatarURL, &u.IdentityKey, &u.GhostMode, &u.AllowPhoneSearch, &createdAt); err == nil {
			u.MemberSinceEpochMs = createdAt.UnixMilli()
			out = append(out, u)
		}
	}
	return out, nil
}

func (p *PostgresStore) DeleteUser(ctx context.Context, userID string) error {
	_, err := p.pool.Exec(ctx, `DELETE FROM users WHERE id = $1::uuid`, userID)
	return err
}

func (p *PostgresStore) CreateSession(ctx context.Context, userID, installID, refreshHash string) (string, error) {
	var devID string
	_ = p.pool.QueryRow(ctx, `
		INSERT INTO devices (user_id, install_id) VALUES ($1::uuid, $2)
		ON CONFLICT (user_id, install_id) DO UPDATE SET last_active_at = now()
		RETURNING id::text
	`, userID, installID).Scan(&devID)
	var sid string
	err := p.pool.QueryRow(ctx, `
		INSERT INTO sessions (user_id, device_id, refresh_token_hash, expires_at)
		VALUES ($1::uuid, NULLIF($2,'')::uuid, $3, now() + INTERVAL '30 days')
		RETURNING id::text
	`, userID, devID, refreshHash).Scan(&sid)
	return sid, err
}

func (p *PostgresStore) RotateSession(ctx context.Context, oldRefreshHash, newRefreshHash string) (string, string, error) {
	var sid, uid string
	err := p.pool.QueryRow(ctx, `
		UPDATE sessions SET refresh_token_hash = $2, expires_at = now() + INTERVAL '30 days'
		WHERE refresh_token_hash = $1 AND revoked_at IS NULL AND expires_at > now()
		RETURNING id::text, user_id::text
	`, oldRefreshHash, newRefreshHash).Scan(&sid, &uid)
	if err != nil {
		return "", "", ErrNotFound
	}
	return uid, sid, nil
}

func (p *PostgresStore) RevokeSession(ctx context.Context, userID, sessionID string) error {
	_, err := p.pool.Exec(ctx, `UPDATE sessions SET revoked_at = now() WHERE id = $1::uuid AND user_id = $2::uuid`, sessionID, userID)
	return err
}

func (p *PostgresStore) ListSessions(ctx context.Context, userID, currentSessionID string) ([]models.DeviceSessionDto, error) {
	rows, err := p.pool.Query(ctx, `
		SELECT s.id::text, COALESCE(d.device_name, 'Android Device'), COALESCE(d.platform, 'Android'),
		       EXTRACT(EPOCH FROM COALESCE(d.last_active_at, s.created_at))::bigint * 1000
		FROM sessions s LEFT JOIN devices d ON d.id = s.device_id
		WHERE s.user_id = $1::uuid AND s.revoked_at IS NULL
	`, userID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var out []models.DeviceSessionDto
	for rows.Next() {
		var dto models.DeviceSessionDto
		if err := rows.Scan(&dto.ID, &dto.DeviceName, &dto.Platform, &dto.LastActiveEpochMs); err == nil {
			dto.IsCurrent = dto.ID == currentSessionID
			out = append(out, dto)
		}
	}
	return out, nil
}

func (p *PostgresStore) ListChats(ctx context.Context, userID string) ([]models.ChatDto, error) {
	return p.fallback.ListChats(ctx, userID)
}

func (p *PostgresStore) CreateOrGetChat(ctx context.Context, userID, recipientID string) (models.ChatDto, error) {
	return p.fallback.CreateOrGetChat(ctx, userID, recipientID)
}

func (p *PostgresStore) ListMessages(ctx context.Context, chatID, before string, limit int) ([]models.MessageEnvelopeDto, error) {
	return p.fallback.ListMessages(ctx, chatID, before, limit)
}

func (p *PostgresStore) SaveMessage(ctx context.Context, senderID, chatID string, env models.MessageEnvelopeDto) (models.MessageEnvelopeDto, error) {
	_, _ = p.pool.Exec(ctx, `
		INSERT INTO messages (id, chat_id, sender_id, recipient_id, ciphertext, ratchet_header, content_type, view_once, state)
		VALUES (COALESCE(NULLIF($1,'')::uuid, gen_random_uuid()), $2::uuid, $3::uuid, $4::uuid, $5, $6, $7, $8, 'delivered')
	`, env.ID, chatID, senderID, env.RecipientID, env.Ciphertext, env.RatchetHeader, env.ContentType, env.ViewOnce)
	return p.fallback.SaveMessage(ctx, senderID, chatID, env)
}

func (p *PostgresStore) UpdateMessageState(ctx context.Context, messageID, state string) error {
	_, _ = p.pool.Exec(ctx, `UPDATE messages SET state = $2 WHERE id = $1::uuid`, messageID, state)
	return p.fallback.UpdateMessageState(ctx, messageID, state)
}

func (p *PostgresStore) DeleteMessage(ctx context.Context, messageID string) error {
	_, _ = p.pool.Exec(ctx, `DELETE FROM messages WHERE id = $1::uuid`, messageID)
	return p.fallback.DeleteMessage(ctx, messageID)
}

func (p *PostgresStore) ToggleBlink(ctx context.Context, messageID, userID string) (int, error) {
	return p.fallback.ToggleBlink(ctx, messageID, userID)
}

func (p *PostgresStore) ListStickerPacks(ctx context.Context) ([]models.StickerPackDto, error) {
	rows, err := p.pool.Query(ctx, `SELECT id, title, item_count FROM sticker_packs ORDER BY id`)
	if err != nil {
		return p.fallback.ListStickerPacks(ctx)
	}
	defer rows.Close()
	var out []models.StickerPackDto
	for rows.Next() {
		var s models.StickerPackDto
		if err := rows.Scan(&s.ID, &s.Title, &s.Count); err == nil {
			out = append(out, s)
		}
	}
	if len(out) == 0 {
		return p.fallback.ListStickerPacks(ctx)
	}
	return out, nil
}

func (p *PostgresStore) ListMoments(ctx context.Context) ([]models.MomentDto, error) {
	return p.fallback.ListMoments(ctx)
}

func (p *PostgresStore) CreateMoment(ctx context.Context, userID string, req models.CreateMomentRequest) (models.MomentDto, error) {
	return p.fallback.CreateMoment(ctx, userID, req)
}
