package main

import (
	"math"
	"sort"
	"strings"
	"time"
)

type BookReview struct {
	Login   string   `json:"login"`
	Text    string   `json:"text"`
	Spoiler bool     `json:"spoiler,omitempty"`
	At      int64    `json:"at"`
	Likes   []string `json:"likes,omitempty"`
	Reports []string `json:"reports,omitempty"`
	Hidden  bool     `json:"hidden,omitempty"`
}

type BookRatings struct {
	Title   string                 `json:"title"`
	Author  string                 `json:"author"`
	Stars   map[string]float64     `json:"stars"`
	Reviews map[string]*BookReview `json:"reviews"`
}

func (c *Chat) bookRatings(key string, create bool) *BookRatings {
	r := c.ratings[key]
	if r == nil && create {
		r = &BookRatings{Stars: map[string]float64{}, Reviews: map[string]*BookReview{}}
		c.ratings[key] = r
	}
	return r
}

func (c *Chat) reviewView(r *BookRatings, rv *BookReview, viewer string) map[string]any {
	return map[string]any{
		"login": rv.Login, "text": rv.Text, "spoiler": rv.Spoiler, "at": rv.At,
		"stars": r.Stars[rv.Login], "likes": len(rv.Likes), "liked": viewer != "" && contains(rv.Likes, viewer),
	}
}

func (c *Chat) visibleReviews(r *BookRatings, viewer string) []*BookReview {
	list := []*BookReview{}
	for _, rv := range r.Reviews {
		if rv.Hidden && rv.Login != viewer {
			continue
		}
		list = append(list, rv)
	}
	sort.Slice(list, func(i, j int) bool {
		if len(list[i].Likes) != len(list[j].Likes) {
			return len(list[i].Likes) > len(list[j].Likes)
		}
		return list[i].At > list[j].At
	})
	return list
}

func (c *Chat) ratingSummary(key, viewer string, top int) map[string]any {
	r := c.bookRatings(key, false)
	out := map[string]any{"key": key, "avg": 0.0, "count": 0, "dist": []int{0, 0, 0, 0, 0}, "reviews": []any{}, "total": 0}
	if r == nil {
		return out
	}
	dist := []int{0, 0, 0, 0, 0}
	sum := 0.0
	for _, s := range r.Stars {
		sum += s
		i := int(math.Ceil(s)) - 1
		if i < 0 {
			i = 0
		}
		if i > 4 {
			i = 4
		}
		dist[i]++
	}
	n := len(r.Stars)
	if n > 0 {
		out["avg"] = math.Round(sum/float64(n)*10) / 10
	}
	out["count"] = n
	out["dist"] = dist
	list := c.visibleReviews(r, viewer)
	out["total"] = len(list)
	shown := []any{}
	for i, rv := range list {
		if i >= top {
			break
		}
		shown = append(shown, c.reviewView(r, rv, viewer))
	}
	out["reviews"] = shown
	if viewer != "" {
		mine := map[string]any{"stars": r.Stars[viewer], "published": false}
		if rv := r.Reviews[viewer]; rv != nil {
			mine["published"] = true
			mine["text"] = rv.Text
			mine["hidden"] = rv.Hidden
		}
		out["mine"] = mine
	}
	return out
}

func (c *Chat) ratingRead(op string, b *chatReq, viewer string) (any, *apiError) {
	key := clip(strings.TrimSpace(b.Key), 40)
	if key == "" {
		return nil, fail(400, "book", "Нет книги")
	}
	switch op {
	case "get":
		return c.ratingSummary(key, viewer, 3), nil
	case "list":
		r := c.bookRatings(key, false)
		out := []any{}
		if r != nil {
			list := c.visibleReviews(r, viewer)
			from := bound(b.Upto, 0, len(list))
			for i := from; i < len(list) && i < from+50; i++ {
				out = append(out, c.reviewView(r, list[i], viewer))
			}
		}
		return map[string]any{"reviews": out}, nil
	}
	return nil, fail(404, "not_found", "Неизвестный запрос")
}

func (c *Chat) ratingOp(op string, b *chatReq, login string, now time.Time) (any, *apiError) {
	key := clip(strings.TrimSpace(b.Key), 40)
	if key == "" {
		return nil, fail(400, "book", "Нет книги")
	}
	switch op {
	case "set":
		stars := math.Round(b.P*2) / 2
		if stars <= 0 {
			if r := c.bookRatings(key, false); r != nil {
				delete(r.Stars, login)
				c.mark("ratings")
			}
			return c.ratingSummary(key, login, 3), nil
		}
		if stars > 5 {
			stars = 5
		}
		r := c.bookRatings(key, true)
		if r.Title == "" {
			r.Title, r.Author = clip(b.Title, 160), clip(b.Author, 120)
		}
		r.Stars[login] = stars
		c.mark("ratings")
		return c.ratingSummary(key, login, 3), nil
	case "review":
		r := c.bookRatings(key, true)
		if !b.On {
			delete(r.Reviews, login)
			c.mark("ratings")
			return c.ratingSummary(key, login, 3), nil
		}
		if _, banned := c.cfg.Bans[login]; banned {
			return nil, fail(403, "ban", "Ты не можешь публиковать отзывы")
		}
		text := clip(cleanText(b.Text), 1000)
		if text == "" {
			return nil, fail(400, "empty", "Напиши пару слов о книге")
		}
		if e := c.checkText(text); e != nil {
			return nil, e
		}
		if r.Title == "" {
			r.Title, r.Author = clip(b.Title, 160), clip(b.Author, 120)
		}
		old := r.Reviews[login]
		rv := &BookReview{Login: login, Text: text, Spoiler: b.Kind == "spoiler", At: now.UnixMilli()}
		if old != nil && old.Text == text {
			rv.Likes, rv.Reports, rv.Hidden, rv.At = old.Likes, old.Reports, old.Hidden, old.At
		} else if old != nil {
			rv.Likes = old.Likes
		}
		r.Reviews[login] = rv
		c.mark("ratings")
		return c.ratingSummary(key, login, 3), nil
	case "like":
		r := c.bookRatings(key, false)
		target := strings.ToLower(strings.TrimSpace(b.Login))
		if r == nil || r.Reviews[target] == nil {
			return nil, fail(404, "gone", "Отзыв удалён")
		}
		rv := r.Reviews[target]
		if target == login {
			return nil, fail(400, "own", "Это твой отзыв")
		}
		if contains(rv.Likes, login) {
			rv.Likes = without(rv.Likes, login)
		} else {
			rv.Likes = append(rv.Likes, login)
		}
		c.mark("ratings")
		return c.reviewView(r, rv, login), nil
	case "report":
		r := c.bookRatings(key, false)
		target := strings.ToLower(strings.TrimSpace(b.Login))
		if r == nil || r.Reviews[target] == nil {
			return nil, fail(404, "gone", "Отзыв удалён")
		}
		rv := r.Reviews[target]
		if target == login {
			return nil, fail(400, "own", "Нельзя пожаловаться на свой отзыв")
		}
		if !contains(rv.Reports, login) {
			rv.Reports = append(rv.Reports, login)
		}
		if len(rv.Reports) >= 3 || c.staff(login) {
			rv.Hidden = true
		}
		c.mark("ratings")
		return map[string]any{"ok": true}, nil
	}
	return nil, fail(404, "not_found", "Неизвестный запрос")
}
