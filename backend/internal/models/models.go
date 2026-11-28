package models

type RequestOtpRequest struct {
	Phone     string `json:"phone"`
	InstallID string `json:"installId"`
}

type RequestOtpResponse struct {
	Sent              bool `json:"sent"`
	RetryAfterSeconds int  `json:"retryAfterSeconds"`
	TTLSeconds        int  `json:"ttlSeconds"`
}

type VerifyOtpRequest struct {
	Phone     string `json:"phone"`
	Code      string `json:"code"`
	InstallID string `json:"installId"`
}

type VerifyOtpResponse struct {
	Verified      bool   `json:"verified"`
	AccessToken   string `json:"accessToken"`
	RefreshToken  string `json:"refreshToken"`
	SessionID     string `json:"sessionId"`
	AccountExists bool   `json:"accountExists"`
}

type LookupPhoneRequest struct {
	Phone string `json:"phone"`
}

type LookupPhoneResponse struct {
	Exists bool `json:"exists"`
}

type RegisterRequest struct {
	Phone          string   `json:"phone"`
	Nickname       string   `json:"nickname"`
	BID            string   `json:"bID"`
	AvatarURL      *string  `json:"avatarUrl,omitempty"`
	IdentityKey    string   `json:"identityKey"`
	SignedPreKey   string   `json:"signedPreKey"`
	OneTimePreKeys []string `json:"oneTimePreKeys"`
}

type UserDto struct {
	ID                 string  `json:"id"`
	BID                string  `json:"bID"`
	Nickname           string  `json:"nickname"`
	AvatarURL          *string `json:"avatarUrl,omitempty"`
	IdentityKey        *string `json:"identityKey,omitempty"`
	GhostMode          bool    `json:"ghostMode"`
	AllowPhoneSearch   bool    `json:"allowPhoneSearch"`
	IsOnline           bool    `json:"isOnline"`
	MemberSinceEpochMs int64   `json:"memberSinceEpochMs"`
}

type RegisterResponse struct {
	User         UserDto `json:"user"`
	AccessToken  string  `json:"accessToken"`
	RefreshToken string  `json:"refreshToken"`
}

type RefreshRequest struct {
	RefreshToken string `json:"refreshToken"`
}

type RefreshResponse struct {
	AccessToken  string `json:"accessToken"`
	RefreshToken string `json:"refreshToken"`
}

type PatchMeRequest struct {
	Nickname         *string `json:"nickname,omitempty"`
	AvatarURL        *string `json:"avatarUrl,omitempty"`
	GhostMode        *bool   `json:"ghostMode,omitempty"`
	AllowPhoneSearch *bool   `json:"allowPhoneSearch,omitempty"`
}

type ChatDto struct {
	ID                   string  `json:"id"`
	PeerID               string  `json:"peerId"`
	PeerBid              string  `json:"peerBid"`
	PeerName             string  `json:"peerName"`
	PeerAvatarURL        *string `json:"peerAvatarUrl,omitempty"`
	IsSystemChannel      bool    `json:"isSystemChannel"`
	IsVerified           bool    `json:"isVerified"`
	UnreadCount          int     `json:"unreadCount"`
	IsPinned             bool    `json:"isPinned"`
	IsMuted              bool    `json:"isMuted"`
	LastMessagePreview   string  `json:"lastMessagePreview"`
	LastMessageAtEpochMs int64   `json:"lastMessageAtEpochMs"`
}

type CreateChatRequest struct {
	RecipientID string `json:"recipientId"`
}

type MessageEnvelopeDto struct {
	ID            string  `json:"id"`
	ChatID        string  `json:"chatId"`
	SenderID      string  `json:"senderId"`
	RecipientID   string  `json:"recipientId"`
	Ciphertext    string  `json:"ciphertext"`
	RatchetHeader string  `json:"ratchetHeader"`
	ContentType   string  `json:"contentType"`
	MediaID       *string `json:"mediaId,omitempty"`
	ExpiresAt     *string `json:"expiresAt,omitempty"`
	ViewOnce      bool    `json:"viewOnce"`
	CreatedAt     string  `json:"createdAt"`
	State         string  `json:"state"`
	ReplyToID     *string `json:"replyToId,omitempty"`
	BlinkedByMe   bool    `json:"blinkedByMe"`
	BlinkCount    int     `json:"blinkCount"`
}

type SendMessageRequest struct {
	Envelope MessageEnvelopeDto `json:"envelope"`
}

type UpdateMessageStateRequest struct {
	State string `json:"state"`
}

type PresignMediaRequest struct {
	MimeType string `json:"mimeType"`
	Size     int64  `json:"size"`
	Purpose  string `json:"purpose"`
}

type PresignMediaResponse struct {
	MediaID     string `json:"mediaId"`
	UploadURL   string `json:"uploadUrl"`
	DownloadURL string `json:"downloadUrl"`
}

type InitiateCallRequest struct {
	CalleeID string `json:"calleeId"`
	Type     string `json:"type"`
}

type InitiateCallResponse struct {
	CallID     string `json:"callId"`
	RoomName   string `json:"roomName"`
	RoomToken  string `json:"roomToken"`
	LivekitURL string `json:"livekitUrl"`
}

type DeviceSessionDto struct {
	ID                string `json:"id"`
	DeviceName        string `json:"deviceName"`
	Platform          string `json:"platform"`
	LastActiveEpochMs int64  `json:"lastActiveEpochMs"`
	IsCurrent         bool   `json:"isCurrent"`
}

type StickerPackDto struct {
	ID    string `json:"id"`
	Title string `json:"title"`
	Count int    `json:"count"`
}

type GifResultDto struct {
	ID         string `json:"id"`
	Title      string `json:"title"`
	PreviewURL string `json:"previewUrl"`
	Mp4URL     string `json:"mp4Url"`
}

type MomentDto struct {
	ID               string  `json:"id"`
	AuthorID         string  `json:"authorId"`
	AuthorName       string  `json:"authorName"`
	AuthorBid        string  `json:"authorBid"`
	MediaID          *string `json:"mediaId,omitempty"`
	Caption          string  `json:"caption"`
	CreatedAtEpochMs int64   `json:"createdAtEpochMs"`
	ExpiresAtEpochMs int64   `json:"expiresAtEpochMs"`
}

type CreateMomentRequest struct {
	MediaID *string `json:"mediaId,omitempty"`
	Caption string  `json:"caption"`
}

type WsEventDto struct {
	Type             string  `json:"type"`
	ChatID           *string `json:"chatId,omitempty"`
	MessageID        *string `json:"messageId,omitempty"`
	SenderID         *string `json:"senderId,omitempty"`
	BID              *string `json:"bID,omitempty"`
	Available        *bool   `json:"available,omitempty"`
	State            *string `json:"state,omitempty"`
	CallID           *string `json:"callId,omitempty"`
	CallType         *string `json:"callType,omitempty"`
	RoomName         *string `json:"roomName,omitempty"`
	RoomToken        *string `json:"roomToken,omitempty"`
	Payload          *string `json:"payload,omitempty"`
	TimestampEpochMs int64   `json:"timestampEpochMs"`
}
