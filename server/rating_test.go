package main

import (
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func TestRatings(t *testing.T) {
	fs := fakeS3()
	defer fs.Close()
	s3 := &S3{Host: strings.TrimPrefix(fs.URL, "https://"), Region: "ru-3", Access: "a", Secret: "b", Client: fs.Client()}
	st, _ := NewStore(s3)
	app := &App{presence: &Presence{seen: map[string]time.Time{}}, st: st, pending: map[string]map[string]*pendingUpload{}, limiter: &Limiter{hits: map[string][]time.Time{}, fails: map[string][]time.Time{}}}
	app.chat = NewChat(s3, nil)
	srv := httptest.NewServer(http.HandlerFunc(app.route))
	defer srv.Close()
	users := map[string]*client{}
	for _, l := range []string{"anna", "boris", "vera", "gleb"} {
		c := &client{t: t, srv: srv}
		_, out := c.call("/v1/register", map[string]any{"login": l, "password": "secret123", "sync": "ABCDE-FGHJK-MNPQR"})
		c.token = out["token"].(string)
		users[l] = c
	}
	a, b, v, g := users["anna"], users["boris"], users["vera"], users["gleb"]
	key := "b:00aa11bb22cc33dd"
	a.call("/v1/chat/rate/set", map[string]any{"key": key, "title": "Идиот", "author": "Достоевский", "p": 5})
	b.call("/v1/chat/rate/set", map[string]any{"key": key, "p": 4})
	_, out := v.call("/v1/chat/rate/set", map[string]any{"key": key, "p": 3.5})
	if out["count"].(float64) != 3 || out["avg"].(float64) != 4.2 {
		t.Fatal("summary", out)
	}
	if code, out := a.call("/v1/chat/rate/review", map[string]any{"key": key, "on": true, "text": "Сильная книга"}); code != 200 || out["total"].(float64) != 1 {
		t.Fatal(code, out)
	}
	b.call("/v1/chat/rate/review", map[string]any{"key": key, "on": true, "text": "Князь Мышкин — лучший герой", "kind": "spoiler"})
	b.call("/v1/chat/rate/like", map[string]any{"key": key, "login": "anna"})
	guest := &client{t: t, srv: srv}
	_, out = guest.call("/v1/chat/rate/get", map[string]any{"key": key})
	rs := out["reviews"].([]any)
	if len(rs) != 2 || rs[0].(map[string]any)["login"] != "anna" {
		t.Fatal("order", rs)
	}
	if code, _ := guest.call("/v1/chat/rate/set", map[string]any{"key": key, "p": 1}); code != 401 {
		t.Fatal("guest set", code)
	}
	for _, c := range []*client{a, v, g} {
		c.call("/v1/chat/rate/report", map[string]any{"key": key, "login": "boris", "reason": "spoiler"})
	}
	_, out = guest.call("/v1/chat/rate/get", map[string]any{"key": key})
	if out["total"].(float64) != 1 {
		t.Fatal("hidden after reports", out)
	}
	if code, _ := a.call("/v1/chat/rate/review", map[string]any{"key": key, "on": true, "text": "смотри http://spam.example"}); code == 200 {
		t.Fatal("link filter")
	}
	a.call("/v1/chat/rate/review", map[string]any{"key": key, "on": false})
	_, out = a.call("/v1/chat/rate/get", map[string]any{"key": key})
	if out["mine"].(map[string]any)["published"] != false {
		t.Fatal("unpublish", out["mine"])
	}
}
