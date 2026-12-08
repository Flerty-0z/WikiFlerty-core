package main

import (
	"encoding/json"
	"fmt"
	"sort"
	"strings"
	"time"
)

const clubMax = 5
const clubNotesMax = 3000
const clubPerUser = 30

const clubFree = 2

type ClubPos struct {
	P       float64 `json:"p"`
	Ch      int     `json:"ch"`
	Top     int     `json:"top"`
	TopP    float64 `json:"topP"`
	ChTitle string  `json:"chTitle,omitempty"`
	At      int64   `json:"at"`
}

type ClubReply struct {
	ID   int64  `json:"id"`
	From string `json:"from"`
	Text string `json:"text"`
	At   int64  `json:"at"`
}

type ClubNote struct {
	ID      int64               `json:"id"`
	Ref     string              `json:"ref,omitempty"`
	From    string              `json:"from"`
	Ch      int                 `json:"ch"`
	P       float64             `json:"p"`
	Loc     string              `json:"loc,omitempty"`
	Excerpt string              `json:"excerpt,omitempty"`
	Text    string              `json:"text,omitempty"`
	Color   string              `json:"color,omitempty"`
	At      int64               `json:"at"`
	Reacts  map[string][]string `json:"reacts,omitempty"`
	Replies []ClubReply         `json:"replies,omitempty"`
}

type ClubEvent struct {
	Kind  string  `json:"kind"`
	From  string  `json:"from"`
	Ch    int     `json:"ch"`
	Title string  `json:"title,omitempty"`
	P     float64 `json:"p"`
	At    int64   `json:"at"`
}

const clubEventsMax = 200

type Club struct {
	ID      string             `json:"id"`
	Owner   string             `json:"owner"`
	Book    string             `json:"book"`
	Title   string             `json:"title"`
	Author  string             `json:"author"`
	Members []string           `json:"members"`
	Invites []string           `json:"invites,omitempty"`
	Pos     map[string]ClubPos `json:"pos,omitempty"`
	Notes   []*ClubNote        `json:"notes,omitempty"`
	Events  []ClubEvent        `json:"events,omitempty"`
	Src     string             `json:"src,omitempty"`
	Created int64              `json:"created"`
	Ver     int64              `json:"ver"`
}

func (c *Chat) clubOf(id, login string) (*Club, *apiError) {
	cl := c.clubs[id]
	if cl == nil {
		return nil, fail(404, "club", "Клуб не найден")
	}
	if cl.Pos == nil {
		cl.Pos = map[string]ClubPos{}
	}
	if !contains(cl.Members, login) {
		return nil, fail(403, "club", "Ты не в этом клубе")
	}
	return cl, nil
}

func (c *Chat) clubEvent(cl *Club, e ClubEvent) {
	cl.Events = append(cl.Events, e)
	if len(cl.Events) > clubEventsMax {
		cl.Events = cl.Events[len(cl.Events)-clubEventsMax:]
	}
}

func (c *Chat) clubTouch(cl *Club) {
	cl.Ver++
	c.pulse(cl.Members...)
	c.pulse(cl.Invites...)
	c.mark("clubs")
}

func (c *Chat) clubTell(cl *Club, to []string, from, text string, now time.Time) {
	for _, t := range to {
		if t == from {
			continue
		}
		list := append(c.mentions[t], ChatMention{ID: c.nextID(), Room: "club:" + cl.ID, From: from, Text: clip(text, 90), At: now.UnixMilli(), Title: cl.Title})
		if len(list) > 30 {
			list = list[len(list)-30:]
		}
		c.mentions[t] = list
		c.pulse(t)
		c.pushTo(t)
		c.mark("mentions")
	}
}

func (c *Chat) clubSummary(cl *Club) map[string]any {
	members := []map[string]any{}
	for _, m := range cl.Members {
		p := cl.Pos[m]
		members = append(members, map[string]any{"login": m, "p": p.P, "ch": p.Ch, "chTitle": p.ChTitle, "at": p.At})
	}
	return map[string]any{"id": cl.ID, "owner": cl.Owner, "book": cl.Book, "title": cl.Title, "author": cl.Author, "members": members, "invites": cl.Invites, "ver": cl.Ver, "src": cl.Src}
}

func (c *Chat) clubList(login string) map[string]any {
	mine := []map[string]any{}
	invites := []map[string]any{}
	ids := make([]string, 0, len(c.clubs))
	for id := range c.clubs {
		ids = append(ids, id)
	}
	sort.Strings(ids)
	for _, id := range ids {
		cl := c.clubs[id]
		if contains(cl.Members, login) {
			mine = append(mine, c.clubSummary(cl))
		} else if contains(cl.Invites, login) {
			invites = append(invites, map[string]any{"id": cl.ID, "from": cl.Owner, "book": cl.Book, "title": cl.Title, "author": cl.Author, "members": len(cl.Members), "src": cl.Src})
		}
	}
	return map[string]any{"clubs": mine, "invites": invites}
}

func (c *Chat) clubOwned(login string) int {
	n := 0
	for _, cl := range c.clubs {
		if cl.Owner == login {
			n++
		}
	}
	return n
}

func (c *Chat) clubCount(login string) int {
	n := 0
	for _, cl := range c.clubs {
		if contains(cl.Members, login) {
			n++
		}
	}
	return n
}

func (c *Chat) clubOp(op string, b *chatReq, login string, now time.Time) (any, *apiError) {
	switch op {
	case "list":
		return c.clubList(login), nil
	case "create":
		key := clip(strings.TrimSpace(b.Key), 40)
		if key == "" || strings.TrimSpace(b.Title) == "" {
			return nil, fail(400, "book", "Нет книги")
		}
		for _, cl := range c.clubs {
			if cl.Book == key && contains(cl.Members, login) {
				return map[string]any{"club": c.clubSummary(cl)}, nil
			}
		}
		if c.clubCount(login) >= clubPerUser {
			return nil, fail(429, "many", "Слишком много клубов")
		}
		if !b.Paid && c.clubOwned(login) >= clubFree {
			return nil, fail(402, "clubs", "Бесплатно можно вести 2 клуба одновременно. С «Облако+» — без ограничений, а вступать в клубы можно всегда")
		}
		id := fmt.Sprintf("c%x", now.UnixNano())
		cl := &Club{ID: id, Owner: login, Book: key, Title: clip(b.Title, 160), Author: clip(b.Author, 120), Members: []string{login}, Pos: map[string]ClubPos{}, Src: cleanSrc(b.Src), Created: now.UnixMilli()}
		c.clubs[id] = cl
		c.clubTouch(cl)
		return map[string]any{"club": c.clubSummary(cl)}, nil
	case "answer":
		cl := c.clubs[b.Club]
		if cl == nil || !contains(cl.Invites, login) {
			return nil, fail(404, "club", "Приглашение уже недействительно")
		}
		cl.Invites = without(cl.Invites, login)
		if b.On {
			if len(cl.Members) >= clubMax {
				c.clubTouch(cl)
				return nil, fail(409, "full", "В клубе уже нет мест")
			}
			if c.clubCount(login) >= clubPerUser {
				return nil, fail(429, "many", "Слишком много клубов")
			}
			cl.Members = append(cl.Members, login)
			c.clubEvent(cl, ClubEvent{Kind: "join", From: login, At: now.UnixMilli()})
			c.clubTell(cl, cl.Members, login, "теперь читает вместе с вами", now)
		}
		c.clubTouch(cl)
		return c.clubList(login), nil
	}
	cl, e := c.clubOf(b.Club, login)
	if e != nil {
		return nil, e
	}
	switch op {
	case "invite":
		target := strings.ToLower(strings.TrimSpace(b.Login))
		if target == "" || target == login {
			return nil, fail(400, "login", "Укажи логин друга")
		}
		if contains(cl.Members, target) {
			return nil, fail(409, "member", "Этот читатель уже в клубе")
		}
		if contains(cl.Invites, target) {
			return map[string]any{"club": c.clubSummary(cl)}, nil
		}
		if len(cl.Members)+len(cl.Invites) >= clubMax {
			return nil, fail(409, "full", "В клубе до 5 человек")
		}
		cl.Invites = append(cl.Invites, target)
		c.clubTell(cl, []string{target}, login, "зовёт читать вместе", now)
		c.clubTouch(cl)
		return map[string]any{"club": c.clubSummary(cl)}, nil
	case "cancel":
		target := strings.ToLower(strings.TrimSpace(b.Login))
		if !contains(cl.Invites, target) {
			return map[string]any{"club": c.clubSummary(cl)}, nil
		}
		cl.Invites = without(cl.Invites, target)
		c.clubTouch(cl)
		return map[string]any{"club": c.clubSummary(cl)}, nil
	case "kick":
		target := strings.ToLower(strings.TrimSpace(b.Login))
		if cl.Owner != login || target == login {
			return nil, fail(403, "owner", "Убирать участников может только создатель клуба")
		}
		cl.Members = without(cl.Members, target)
		delete(cl.Pos, target)
		c.clubTouch(cl)
		return map[string]any{"club": c.clubSummary(cl)}, nil
	case "leave":
		cl.Members = without(cl.Members, login)
		delete(cl.Pos, login)
		if len(cl.Members) == 0 {
			delete(c.clubs, cl.ID)
			c.mark("clubs")
			return c.clubList(login), nil
		}
		if cl.Owner == login {
			cl.Owner = cl.Members[0]
		}
		c.clubTouch(cl)
		return c.clubList(login), nil
	case "progress":
		old := cl.Pos[login]
		p := ClubPos{P: clampF(b.P), Ch: bound(b.Ch, 0, 100000), ChTitle: clip(b.ChTitle, 120), At: now.UnixMilli(), Top: old.Top, TopP: old.TopP}
		if p.P > p.TopP {
			p.TopP = p.P
		}
		if p.Ch > p.Top {
			p.Top = p.Ch
		}
		cl.Pos[login] = p
		if old.At > 0 && p.Top > old.Top {
			title := strings.TrimSpace(old.ChTitle)
			text := "дочитал(а) главу"
			if title != "" {
				text = "дочитал(а) главу «" + title + "»"
			}
			c.clubTell(cl, cl.Members, login, text, now)
			c.clubEvent(cl, ClubEvent{Kind: "chapter", From: login, Ch: old.Ch, Title: title, P: p.P, At: now.UnixMilli()})
		}
		c.clubTouch(cl)
		return map[string]any{"ok": true, "ver": cl.Ver}, nil
	case "source":
		src := cleanSrc(b.Src)
		if src == "" || (cl.Src != "" && login != cl.Owner) {
			return map[string]any{"club": c.clubSummary(cl)}, nil
		}
		cl.Src = src
		c.clubTouch(cl)
		return map[string]any{"club": c.clubSummary(cl)}, nil
	case "state":
		return c.clubState(cl, login, b.P), nil
	case "note":
		text := clip(cleanText(b.Text), 2000)
		excerpt := clip(strings.TrimSpace(b.Excerpt), 600)
		if text != "" {
			if e := c.checkText(text); e != nil {
				return nil, e
			}
		}
		ref := clip(b.Ref, 80)
		if ref != "" {
			for _, n := range cl.Notes {
				if n.From == login && n.Ref == ref {
					n.Text, n.Excerpt, n.Color = text, excerpt, clip(b.Color, 12)
					if b.Loc != "" {
						n.Loc = clip(b.Loc, 4000)
					}
					c.clubTouch(cl)
					return map[string]any{"note": n}, nil
				}
			}
		}
		if len(cl.Notes) >= clubNotesMax {
			return nil, fail(409, "full", "В клубе слишком много заметок")
		}
		n := &ClubNote{ID: c.nextID(), Ref: ref, From: login, Ch: bound(b.Ch, 0, 100000), P: clampF(b.P), Loc: clip(b.Loc, 4000), Excerpt: excerpt, Text: text, Color: clip(b.Color, 12), At: now.UnixMilli()}
		cl.Notes = append(cl.Notes, n)
		c.clubTouch(cl)
		return map[string]any{"note": n}, nil
	case "unnote":
		out := []*ClubNote{}
		for _, n := range cl.Notes {
			if n.From == login && ((b.ID != 0 && n.ID == b.ID) || (b.Ref != "" && n.Ref == b.Ref)) {
				continue
			}
			out = append(out, n)
		}
		cl.Notes = out
		c.clubTouch(cl)
		return map[string]any{"ok": true}, nil
	case "react":
		if !reactKinds[b.Kind] {
			return nil, fail(400, "kind", "Неизвестная реакция")
		}
		n := clubNote(cl, b.ID)
		if n == nil {
			return nil, fail(404, "gone", "Заметка удалена")
		}
		if n.Reacts == nil {
			n.Reacts = map[string][]string{}
		}
		list := n.Reacts[b.Kind]
		if contains(list, login) {
			n.Reacts[b.Kind] = without(list, login)
			if len(n.Reacts[b.Kind]) == 0 {
				delete(n.Reacts, b.Kind)
			}
		} else {
			n.Reacts[b.Kind] = append(list, login)
		}
		c.clubTouch(cl)
		return map[string]any{"note": n}, nil
	case "reply":
		n := clubNote(cl, b.ID)
		if n == nil {
			return nil, fail(404, "gone", "Заметка удалена")
		}
		text := clip(cleanText(b.Text), 1000)
		if text == "" {
			return nil, fail(400, "empty", "Пустое сообщение")
		}
		if e := c.checkText(text); e != nil {
			return nil, e
		}
		if len(n.Replies) >= 200 {
			return nil, fail(409, "full", "Слишком много ответов")
		}
		n.Replies = append(n.Replies, ClubReply{ID: c.nextID(), From: login, Text: text, At: now.UnixMilli()})
		to := []string{n.From}
		for _, r := range n.Replies {
			if !contains(to, r.From) {
				to = append(to, r.From)
			}
		}
		c.clubTell(cl, to, login, "ответил(а) на заметку: "+text, now)
		c.clubTouch(cl)
		return map[string]any{"note": n}, nil
	}
	return nil, fail(404, "not_found", "Неизвестный запрос")
}

func clubNote(cl *Club, id int64) *ClubNote {
	for _, n := range cl.Notes {
		if n.ID == id {
			return n
		}
	}
	return nil
}

func clampF(v float64) float64 {
	if v < 0 {
		return 0
	}
	if v > 1 {
		return 1
	}
	return v
}

func (c *Chat) clubState(cl *Club, login string, p float64) map[string]any {
	top := cl.Pos[login].TopP
	if p > top {
		top = p
	}
	notes := []*ClubNote{}
	ahead := map[int]int{}
	for _, n := range cl.Notes {
		if n.From == login || n.P <= top+0.002 {
			notes = append(notes, n)
		} else {
			ahead[n.Ch]++
		}
	}
	locked := []map[string]any{}
	keys := []int{}
	for k := range ahead {
		keys = append(keys, k)
	}
	sort.Ints(keys)
	for _, k := range keys {
		locked = append(locked, map[string]any{"ch": k, "count": ahead[k]})
	}
	events := []ClubEvent{}
	hidden := 0
	for _, e := range cl.Events {
		if e.From == login || e.P <= top+0.002 {
			events = append(events, e)
		} else {
			hidden++
		}
	}
	if len(events) > 50 {
		events = events[len(events)-50:]
	}
	out := c.clubSummary(cl)
	out["notes"] = notes
	out["locked"] = locked
	out["events"] = events
	out["hiddenEvents"] = hidden
	return out
}

func cleanSrc(s string) string {
	s = strings.TrimSpace(s)
	if len(s) > 1500 || !strings.HasPrefix(s, "{") || !json.Valid([]byte(s)) {
		return ""
	}
	return s
}
