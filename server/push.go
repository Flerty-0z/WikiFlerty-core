package main

import (
	"bytes"
	"crypto"
	"crypto/rand"
	"crypto/rsa"
	"crypto/sha256"
	"crypto/x509"
	"encoding/base64"
	"encoding/json"
	"encoding/pem"
	"errors"
	"io"
	"log"
	"net/http"
	"net/url"
	"os"
	"strings"
	"sync"
	"time"
)

const pushPerUser = 5

type pushKey struct {
	Email   string `json:"client_email"`
	Private string `json:"private_key"`
	Project string `json:"project_id"`
	URI     string `json:"token_uri"`
}

type Pusher struct {
	mu     sync.Mutex
	key    pushKey
	rsa    *rsa.PrivateKey
	token  string
	exp    time.Time
	client *http.Client
}

func NewPusher(path string) *Pusher {
	if path == "" {
		return nil
	}
	b, err := os.ReadFile(path)
	if err != nil {
		log.Println("push key:", err)
		return nil
	}
	var k pushKey
	if json.Unmarshal(b, &k) != nil || k.Email == "" || k.Project == "" {
		log.Println("push key: bad file")
		return nil
	}
	block, _ := pem.Decode([]byte(k.Private))
	if block == nil {
		log.Println("push key: no pem")
		return nil
	}
	parsed, err := x509.ParsePKCS8PrivateKey(block.Bytes)
	if err != nil {
		log.Println("push key:", err)
		return nil
	}
	pk, ok := parsed.(*rsa.PrivateKey)
	if !ok {
		return nil
	}
	if k.URI == "" {
		k.URI = "https://oauth2.googleapis.com/token"
	}
	return &Pusher{key: k, rsa: pk, client: &http.Client{Timeout: 15 * time.Second}}
}

func b64(b []byte) string { return base64.RawURLEncoding.EncodeToString(b) }

func (p *Pusher) access() (string, error) {
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.token != "" && time.Until(p.exp) > 5*time.Minute {
		return p.token, nil
	}
	now := time.Now()
	head, _ := json.Marshal(map[string]string{"alg": "RS256", "typ": "JWT"})
	claims, _ := json.Marshal(map[string]any{
		"iss": p.key.Email, "scope": "https://www.googleapis.com/auth/firebase.messaging",
		"aud": p.key.URI, "iat": now.Unix(), "exp": now.Add(time.Hour).Unix(),
	})
	unsigned := b64(head) + "." + b64(claims)
	sum := sha256.Sum256([]byte(unsigned))
	sig, err := rsa.SignPKCS1v15(rand.Reader, p.rsa, crypto.SHA256, sum[:])
	if err != nil {
		return "", err
	}
	form := url.Values{"grant_type": {"urn:ietf:params:oauth:grant-type:jwt-bearer"}, "assertion": {unsigned + "." + b64(sig)}}
	resp, err := p.client.PostForm(p.key.URI, form)
	if err != nil {
		return "", err
	}
	defer resp.Body.Close()
	var out struct {
		Token   string `json:"access_token"`
		Expires int    `json:"expires_in"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&out); err != nil || out.Token == "" {
		return "", errors.New("push token: status " + resp.Status)
	}
	p.token, p.exp = out.Token, now.Add(time.Duration(out.Expires)*time.Second)
	return p.token, nil
}

func (p *Pusher) Send(token, kind string) (gone bool, err error) {
	at, err := p.access()
	if err != nil {
		return false, err
	}
	body, _ := json.Marshal(map[string]any{"message": map[string]any{
		"token":   token,
		"data":    map[string]string{"k": kind},
		"android": map[string]any{"priority": "high", "collapse_key": kind, "ttl": "3600s"},
	}})
	req, _ := http.NewRequest("POST", "https://fcm.googleapis.com/v1/projects/"+p.key.Project+"/messages:send", bytes.NewReader(body))
	req.Header.Set("Authorization", "Bearer "+at)
	req.Header.Set("Content-Type", "application/json")
	resp, err := p.client.Do(req)
	if err != nil {
		return false, err
	}
	defer resp.Body.Close()
	if resp.StatusCode == 200 {
		return false, nil
	}
	msg, _ := io.ReadAll(io.LimitReader(resp.Body, 2048))
	text := string(msg)
	if resp.StatusCode == 404 || strings.Contains(text, "UNREGISTERED") || (resp.StatusCode == 400 && strings.Contains(text, "registration token")) {
		return true, nil
	}
	return false, errors.New("push: " + resp.Status + " " + text)
}

func (c *Chat) pushTo(login string) {
	if c.pusher == nil || len(c.tokens[login]) == 0 {
		return
	}
	if c.pushArmed[login] {
		return
	}
	c.pushArmed[login] = true
	time.AfterFunc(2*time.Second, func() {
		c.mu.Lock()
		delete(c.pushArmed, login)
		list := append([]string{}, c.tokens[login]...)
		c.mu.Unlock()
		var dead []string
		for _, t := range list {
			gone, err := c.pusher.Send(t, "m")
			if err != nil {
				log.Println(err)
			}
			if gone {
				dead = append(dead, t)
			}
		}
		if len(dead) > 0 {
			c.mu.Lock()
			for _, d := range dead {
				c.tokens[login] = without(c.tokens[login], d)
			}
			if len(c.tokens[login]) == 0 {
				delete(c.tokens, login)
			}
			c.mark("push")
			c.mu.Unlock()
		}
	})
}

func (c *Chat) pushOp(b *chatReq, login string) (any, *apiError) {
	t := strings.TrimSpace(b.Text)
	if len(t) < 20 || len(t) > 4096 {
		return nil, fail(400, "bad_request", "Неверный запрос")
	}
	list := without(c.tokens[login], t)
	if b.On {
		list = append(list, t)
		if len(list) > pushPerUser {
			list = list[len(list)-pushPerUser:]
		}
		for other, ts := range c.tokens {
			if other != login && contains(ts, t) {
				c.tokens[other] = without(ts, t)
			}
		}
	}
	if len(list) == 0 {
		delete(c.tokens, login)
	} else {
		c.tokens[login] = list
	}
	c.mark("push")
	return map[string]any{"ok": true, "on": c.pusher != nil}, nil
}
