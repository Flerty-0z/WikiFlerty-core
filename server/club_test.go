package main

import (
	"fmt"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func TestClubs(t *testing.T) {
	fs := fakeS3()
	defer fs.Close()
	s3 := &S3{Host: strings.TrimPrefix(fs.URL, "https://"), Region: "ru-3", Access: "a", Secret: "b", Client: fs.Client()}
	st, _ := NewStore(s3)
	app := &App{presence: &Presence{seen: map[string]time.Time{}}, st: st, pending: map[string]map[string]*pendingUpload{}, limiter: &Limiter{hits: map[string][]time.Time{}, fails: map[string][]time.Time{}}}
	app.chat = NewChat(s3, nil)
	srv := httptest.NewServer(http.HandlerFunc(app.route))
	defer srv.Close()
	users := map[string]*client{}
	for _, l := range []string{"anna", "boris", "vera"} {
		c := &client{t: t, srv: srv}
		_, out := c.call("/v1/register", map[string]any{"login": l, "password": "secret123", "sync": "ABCDE-FGHJK-MNPQR"})
		c.token = out["token"].(string)
		users[l] = c
	}
	a, b, v := users["anna"], users["boris"], users["vera"]
	code, out := a.call("/v1/chat/club/create", map[string]any{"key": "b:0011223344556677", "title": "Мастер и Маргарита", "author": "Булгаков"})
	if code != 200 {
		t.Fatal(code, out)
	}
	id := out["club"].(map[string]any)["id"].(string)
	if code, out = a.call("/v1/chat/club/invite", map[string]any{"club": id, "login": "nobody"}); code != 404 {
		t.Fatal("unknown login", code, out)
	}
	if code, out = a.call("/v1/chat/club/invite", map[string]any{"club": id, "login": "Boris"}); code != 200 {
		t.Fatal(code, out)
	}
	_, out = b.call("/v1/chat/club/list", map[string]any{})
	if len(out["invites"].([]any)) != 1 {
		t.Fatal("invite missing", out)
	}
	if code, out = b.call("/v1/chat/club/state", map[string]any{"club": id}); code != 403 {
		t.Fatal("state before accept", code)
	}
	if code, out = b.call("/v1/chat/club/answer", map[string]any{"club": id, "on": true}); code != 200 || len(out["clubs"].([]any)) != 1 {
		t.Fatal(code, out)
	}
	a.call("/v1/chat/club/progress", map[string]any{"club": id, "p": 0.1, "ch": 1, "chTitle": "Первая"})
	a.call("/v1/chat/club/progress", map[string]any{"club": id, "p": 0.4, "ch": 5, "chTitle": "Пятая"})
	b.call("/v1/chat/club/progress", map[string]any{"club": id, "p": 0.12, "ch": 1, "chTitle": "Первая"})
	code, out = a.call("/v1/chat/club/note", map[string]any{"club": id, "ref": "n1", "ch": 5, "p": 0.4, "loc": "{}", "excerpt": "Рукописи не горят", "text": "Главная фраза"})
	if code != 200 {
		t.Fatal(code, out)
	}
	noteID := out["note"].(map[string]any)["id"]
	a.call("/v1/chat/club/note", map[string]any{"club": id, "ref": "n2", "ch": 1, "p": 0.1, "excerpt": "Никогда не разговаривайте с неизвестными"})
	_, out = b.call("/v1/chat/club/state", map[string]any{"club": id})
	if n := len(out["notes"].([]any)); n != 1 {
		t.Fatal("spoiler filter", n, out)
	}
	if l := out["locked"].([]any); len(l) != 1 {
		t.Fatal("locked", l)
	}
	if code, out = b.call("/v1/chat/club/react", map[string]any{"club": id, "id": noteID, "kind": "heart"}); code != 200 {
		t.Fatal(code, out)
	}
	if code, out = b.call("/v1/chat/club/reply", map[string]any{"club": id, "id": noteID, "text": "Согласен!"}); code != 200 {
		t.Fatal(code, out)
	}
	if len(out["note"].(map[string]any)["replies"].([]any)) != 1 {
		t.Fatal("reply", out)
	}
	_, out = a.call("/v1/chat/state", map[string]any{"mention": 0})
	ms := out["me"].(map[string]any)["mentions"].([]any)
	if len(ms) == 0 || !strings.HasPrefix(ms[len(ms)-1].(map[string]any)["room"].(string), "club:") {
		t.Fatal("club mention", ms)
	}
	a.call("/v1/chat/club/invite", map[string]any{"club": id, "login": "vera"})
	v.call("/v1/chat/club/answer", map[string]any{"club": id, "on": false})
	_, out = v.call("/v1/chat/club/list", map[string]any{})
	if len(out["invites"].([]any)) != 0 || len(out["clubs"].([]any)) != 0 {
		t.Fatal("decline", out)
	}
	a.call("/v1/chat/club/leave", map[string]any{"club": id})
	_, out = b.call("/v1/chat/club/state", map[string]any{"club": id})
	if out["owner"] != "boris" {
		t.Fatal("owner pass", out["owner"])
	}
	if code, _ = b.call("/v1/chat/club/note", map[string]any{"club": id, "text": "заходите на http://spam.example"}); code == 200 {
		t.Fatal("link filter")
	}
}

func TestClubEventsAndSource(t *testing.T) {
	fs := fakeS3()
	defer fs.Close()
	s3 := &S3{Host: strings.TrimPrefix(fs.URL, "https://"), Region: "ru-3", Access: "a", Secret: "b", Client: fs.Client()}
	c := NewChat(s3, nil)
	now := time.Now()
	r, e := c.clubOp("create", &chatReq{Key: "b:1", Title: "T", Src: `{"url":"https://x/b/1/fb2","format":"fb2"}`}, "ann", now)
	if e != nil {
		t.Fatal(e)
	}
	id := r.(map[string]any)["club"].(map[string]any)["id"].(string)
	if c.clubs[id].Src == "" {
		t.Fatal("src not saved")
	}
	c.clubs[id].Invites = []string{"bob"}
	c.clubOp("answer", &chatReq{Club: id, On: true}, "bob", now)
	c.clubOp("progress", &chatReq{Club: id, P: 0.1, Ch: 1}, "ann", now)
	c.clubOp("progress", &chatReq{Club: id, P: 0.5, Ch: 5, ChTitle: "Five"}, "ann", now)
	st := c.clubState(c.clubs[id], "bob", 0.05)
	if n := st["hiddenEvents"].(int); n != 1 {
		t.Fatalf("hidden %d", n)
	}
	if ev := st["events"].([]ClubEvent); len(ev) != 1 || ev[0].Kind != "join" {
		t.Fatalf("events %v", ev)
	}
	if list := c.clubList("bob")["clubs"].([]map[string]any); list[0]["src"] == "" {
		t.Fatal("src not listed")
	}
}

func TestPulseWait(t *testing.T) {
	fs := fakeS3()
	defer fs.Close()
	s3 := &S3{Host: strings.TrimPrefix(fs.URL, "https://"), Region: "ru-3", Access: "a", Secret: "b", Client: fs.Client()}
	st, _ := NewStore(s3)
	app := &App{presence: &Presence{seen: map[string]time.Time{}}, st: st, pending: map[string]map[string]*pendingUpload{}, limiter: &Limiter{hits: map[string][]time.Time{}, fails: map[string][]time.Time{}}}
	app.chat = NewChat(s3, nil)
	srv := httptest.NewServer(http.HandlerFunc(app.route))
	defer srv.Close()
	users := map[string]*client{}
	for _, l := range []string{"anna", "boris"} {
		c := &client{t: t, srv: srv}
		_, out := c.call("/v1/register", map[string]any{"login": l, "password": "secret123", "sync": "ABCDE-FGHJK-MNPQR"})
		c.token = out["token"].(string)
		users[l] = c
	}
	a, b := users["anna"], users["boris"]
	_, first := b.call("/v1/chat/wait", map[string]any{"u": -1, "g": -1})
	u := first["u"].(float64)
	g := first["g"].(float64)
	done := make(chan map[string]any, 1)
	began := time.Now()
	go func() {
		_, out := b.call("/v1/chat/wait", map[string]any{"u": u, "g": g})
		done <- out
	}()
	time.Sleep(300 * time.Millisecond)
	_, out := a.call("/v1/chat/club/create", map[string]any{"key": "b:0011223344556677", "title": "T", "author": "A"})
	id := out["club"].(map[string]any)["id"].(string)
	a.call("/v1/chat/club/invite", map[string]any{"club": id, "login": "boris"})
	select {
	case res := <-done:
		if res["u"].(float64) == u || time.Since(began) > 5*time.Second {
			t.Fatal("no pulse", res)
		}
	case <-time.After(10 * time.Second):
		t.Fatal("wait did not wake")
	}
}

func TestClubFreeLimit(t *testing.T) {
	fs := fakeS3()
	defer fs.Close()
	s3 := &S3{Host: strings.TrimPrefix(fs.URL, "https://"), Region: "ru-3", Access: "a", Secret: "b", Client: fs.Client()}
	c := NewChat(s3, nil)
	now := time.Now()
	for i := 1; i <= 2; i++ {
		if _, e := c.clubOp("create", &chatReq{Key: fmt.Sprintf("b:%d", i), Title: "T"}, "ann", now.Add(time.Duration(i))); e != nil {
			t.Fatal(e)
		}
	}
	if _, e := c.clubOp("create", &chatReq{Key: "b:3", Title: "T"}, "ann", now.Add(4)); e == nil || e.code != "clubs" {
		t.Fatalf("limit %v", e)
	}
	if _, e := c.clubOp("create", &chatReq{Key: "b:3", Title: "T", Paid: true}, "ann", now.Add(5)); e != nil {
		t.Fatal(e)
	}
	r, _ := c.clubOp("create", &chatReq{Key: "b:9", Title: "T"}, "bob", now.Add(9))
	id := r.(map[string]any)["club"].(map[string]any)["id"].(string)
	c.clubs[id].Invites = []string{"ann"}
	if _, e := c.clubOp("answer", &chatReq{Club: id, On: true}, "ann", now); e != nil {
		t.Fatal(e)
	}
}

func TestClubProgressAfterReload(t *testing.T) {
	c := &Chat{clubs: map[string]*Club{"x": {ID: "x", Owner: "a", Members: []string{"a"}}}}
	cl, e := c.clubOf("x", "a")
	if e != nil || cl.Pos == nil {
		t.Fatalf("pos not ready: %v", e)
	}
	cl.Pos["a"] = ClubPos{P: 0.5}
}

func TestGuardedReleasesLock(t *testing.T) {
	c := &Chat{}
	_, e := c.guarded("x", func() (any, *apiError) {
		var m map[string]int
		m["a"] = 1
		return nil, nil
	})
	if e == nil || e.status != 500 {
		t.Fatalf("panic not turned into error")
	}
	if !c.mu.TryLock() {
		t.Fatalf("lock still held")
	}
	c.mu.Unlock()
}
