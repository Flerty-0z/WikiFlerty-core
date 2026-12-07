package main

import (
	"encoding/json"
	"strings"
	"testing"
	"time"
)

func TestProfileStats(t *testing.T) {
	fs := fakeS3()
	defer fs.Close()
	s3 := &S3{Host: strings.TrimPrefix(fs.URL, "https://"), Region: "ru-3", Access: "a", Secret: "b", Client: fs.Client()}
	c := NewChat(s3, nil)
	now := time.Now()
	stats := `{"v":1,"days":{"2026-12-01":[600000,12]},"dayBooks":{"2026-12-01":[[0,600000,12]]},"books":[{"t":"Книга","s":"finished","r":4.5,"ra":1,"tg":["x"]}],"goals":{"dm":20},"freeze":[],"achv":{"u":{"a":1}}}`
	b := &chatReq{Profile: &ChatMember{Reading: "Книга", Hide: []string{"ratings", "goals", "bogus"}}, Stats: json.RawMessage(stats)}
	if _, e := c.saveProfile(b, "anna", now); e != nil {
		t.Fatal(e.text)
	}
	out, e := c.profile("anna")
	if e != nil {
		t.Fatal(e.text)
	}
	o := out.(map[string]any)
	if h := o["hide"].([]string); len(h) != 2 {
		t.Fatalf("hide %v", h)
	}
	st := o["stats"].(map[string]json.RawMessage)
	if _, ok := st["goals"]; ok {
		t.Fatal("goals leaked")
	}
	if strings.Contains(string(st["books"]), `"r"`) || !strings.Contains(string(st["books"]), `"tg"`) {
		t.Fatalf("books %s", st["books"])
	}
	if _, ok := st["days"]; !ok {
		t.Fatal("days missing")
	}
	c.members["anna"].Hide = []string{"goals", "streak", "minutes", "heatmap", "tiles", "year", "top", "status", "ratings", "themes", "achievements", "reading"}
	out, _ = c.profile("anna")
	o = out.(map[string]any)
	st = o["stats"].(map[string]json.RawMessage)
	for _, k := range []string{"days", "dayBooks", "books", "achv", "freeze"} {
		if _, ok := st[k]; ok {
			t.Fatalf("%s leaked", k)
		}
	}
	if o["reading"] != "" {
		t.Fatal("reading leaked")
	}
	c.Flush()
	d := NewChat(s3, nil)
	d.members["anna"] = &ChatMember{}
	d.warmStats("anna")
	if _, ok := d.stats["anna"]; !ok {
		t.Fatal("stats not persisted")
	}
}
