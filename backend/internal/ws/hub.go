package ws

import (
	"encoding/json"
	"net/http"
	"sync"
	"time"

	"github.com/blik-app/blik/backend/internal/auth"
	"github.com/blik-app/blik/backend/internal/models"
	"github.com/gorilla/websocket"
)

type BidChecker func(bid string) bool

type Hub struct {
	upgrader websocket.Upgrader
	tm       *auth.TokenManager
	checkBid BidChecker

	mu      sync.RWMutex
	clients map[string]map[*client]struct{}
}

type client struct {
	userID string
	conn   *websocket.Conn
	send   chan []byte
}

func NewHub(tm *auth.TokenManager, checkBid BidChecker) *Hub {
	return &Hub{
		upgrader: websocket.Upgrader{
			ReadBufferSize:  4096,
			WriteBufferSize: 4096,
			CheckOrigin:     func(r *http.Request) bool { return true },
		},
		tm:       tm,
		checkBid: checkBid,
		clients:  make(map[string]map[*client]struct{}),
	}
}

func (h *Hub) ServeWS(w http.ResponseWriter, r *http.Request) {
	userID := "anonymous"
	if authHeader := r.Header.Get("Authorization"); len(authHeader) > 7 {
		if claims, err := h.tm.VerifyAccessToken(authHeader[7:]); err == nil {
			userID = claims.UserID
		}
	} else if qTok := r.URL.Query().Get("token"); qTok != "" {
		if claims, err := h.tm.VerifyAccessToken(qTok); err == nil {
			userID = claims.UserID
		}
	}

	conn, err := h.upgrader.Upgrade(w, r, nil)
	if err != nil {
		return
	}

	c := &client{
		userID: userID,
		conn:   conn,
		send:   make(chan []byte, 64),
	}
	h.register(c)

	go h.writePump(c)
	go h.readPump(c)
}

func (h *Hub) register(c *client) {
	h.mu.Lock()
	defer h.mu.Unlock()
	if h.clients[c.userID] == nil {
		h.clients[c.userID] = make(map[*client]struct{})
	}
	h.clients[c.userID][c] = struct{}{}
}

func (h *Hub) unregister(c *client) {
	h.mu.Lock()
	defer h.mu.Unlock()
	if set, ok := h.clients[c.userID]; ok {
		delete(set, c)
		if len(set) == 0 {
			delete(h.clients, c.userID)
		}
	}
	close(c.send)
}

func (h *Hub) BroadcastToUser(userID string, evt models.WsEventDto) {
	raw, err := json.Marshal(evt)
	if err != nil {
		return
	}
	h.mu.RLock()
	defer h.mu.RUnlock()
	for c := range h.clients[userID] {
		select {
		case c.send <- raw:
		default:
		}
	}
}

func (h *Hub) readPump(c *client) {
	defer func() {
		h.unregister(c)
		_ = c.conn.Close()
	}()
	_ = c.conn.SetReadDeadline(time.Now().Add(70 * time.Second))
	c.conn.SetPongHandler(func(string) error {
		_ = c.conn.SetReadDeadline(time.Now().Add(70 * time.Second))
		return nil
	})
	for {
		_, msg, err := c.conn.ReadMessage()
		if err != nil {
			break
		}
		var evt models.WsEventDto
		if err := json.Unmarshal(msg, &evt); err != nil {
			continue
		}
		switch evt.Type {
		case "bid.check":
			if evt.BID != nil && h.checkBid != nil {
				avail := h.checkBid(*evt.BID)
				resp := models.WsEventDto{
					Type:             "bid.availability",
					BID:              evt.BID,
					Available:        &avail,
					TimestampEpochMs: time.Now().UnixMilli(),
				}
				if raw, err := json.Marshal(resp); err == nil {
					select {
					case c.send <- raw:
					default:
					}
				}
			}
		case "typing.start", "typing.stop":
			if evt.SenderID != nil {
				h.BroadcastToUser(*evt.SenderID, evt)
			}
		}
	}
}

func (h *Hub) writePump(c *client) {
	ticker := time.NewTicker(30 * time.Second)
	defer func() {
		ticker.Stop()
		_ = c.conn.Close()
	}()
	for {
		select {
		case msg, ok := <-c.send:
			_ = c.conn.SetWriteDeadline(time.Now().Add(10 * time.Second))
			if !ok {
				_ = c.conn.WriteMessage(websocket.CloseMessage, []byte{})
				return
			}
			if err := c.conn.WriteMessage(websocket.TextMessage, msg); err != nil {
				return
			}
		case <-ticker.C:
			_ = c.conn.SetWriteDeadline(time.Now().Add(10 * time.Second))
			if err := c.conn.WriteMessage(websocket.PingMessage, nil); err != nil {
				return
			}
		}
	}
}
