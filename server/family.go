package main

import (
	"net/http"
	"strings"
	"time"
)

func (a *App) familyOwner(u *User, now time.Time) (*User, Plan, bool) {
	owner := u
	if u.Family != "" {
		o, err := a.st.load(u.Family)
		if err != nil || !contains(o.Members, u.Login) {
			return nil, Plan{}, false
		}
		owner = o
	}
	p, ok := owner.active(now)
	if !ok || p.Seats < 2 {
		return nil, Plan{}, false
	}
	return owner, p, true
}

func (a *App) quota(u *User, now time.Time) int64 {
	q := u.Limit
	if p, ok := u.active(now); ok && p.Seats < 2 && p.Limit > q {
		q = p.Limit
	}
	owner, p, ok := a.familyOwner(u, now)
	if !ok {
		return q
	}
	var others int64
	for _, login := range append([]string{owner.Login}, owner.Members...) {
		if login == u.Login {
			continue
		}
		m := owner
		if login != owner.Login {
			var err error
			if m, err = a.st.load(login); err != nil {
				continue
			}
		}
		others += m.Used()
	}
	if shared := p.Limit - others; shared > q {
		return shared
	}
	return q
}

func priceList() []map[string]any {
	out := []map[string]any{}
	for _, id := range []string{"plus", "plus2", "family"} {
		p := plans[id]
		out = append(out, map[string]any{"id": p.ID, "title": p.Title, "limit": p.Limit, "month": p.Price, "year": p.Year, "seats": p.Seats})
	}
	return out
}

func contains(list []string, v string) bool {
	for _, x := range list {
		if x == v {
			return true
		}
	}
	return false
}

func without(list []string, v string) []string {
	out := []string{}
	for _, x := range list {
		if x != v {
			out = append(out, x)
		}
	}
	return out
}

func (a *App) familyView(u *User, now time.Time) map[string]any {
	owner, p, ok := a.familyOwner(u, now)
	if !ok {
		if len(u.Members) > 0 {
			return map[string]any{"owner": u.Login, "members": u.Members, "seats": plans["family"].Seats, "active": false}
		}
		return nil
	}
	var used int64
	usage := map[string]int64{}
	for _, login := range append([]string{owner.Login}, owner.Members...) {
		if login == owner.Login {
			usage[login] = owner.Used()
		} else if m, err := a.st.load(login); err == nil {
			usage[login] = m.Used()
		}
		used += usage[login]
	}
	return map[string]any{"owner": owner.Login, "members": owner.Members, "seats": p.Seats, "active": true, "until": owner.Until, "pool": p.Limit, "used": used, "usage": usage}
}

func (a *App) familyOp(r *http.Request, u *User) (any, *apiError) {
	var b struct {
		Op    string `json:"op"`
		Login string `json:"login"`
	}
	if e := decode(r, &b); e != nil {
		return nil, e
	}
	target := strings.ToLower(strings.TrimSpace(strings.TrimPrefix(strings.TrimSpace(b.Login), "@")))
	now := time.Now()
	switch b.Op {
	case "add":
		p, ok := u.active(now)
		if !ok || p.Seats < 2 {
			return nil, fail(403, "family", "Добавлять читателей можно с тарифом «Семья»")
		}
		if target == "" || target == u.Login || !loginRe.MatchString(target) {
			return nil, fail(400, "login", "Проверь логин")
		}
		if contains(u.Members, target) {
			return a.familyView(u, now), nil
		}
		if len(u.Members) >= p.Seats-1 {
			return nil, fail(400, "full", "В семье уже все места заняты")
		}
		if !a.limiter.allow("family:"+u.Login, 20, time.Hour) {
			return nil, fail(429, "slow", "Слишком много попыток, попробуй через час")
		}
		m, err := a.st.load(target)
		if err == errNotFound {
			return nil, fail(404, "login", "Читателя с логином "+target+" нет")
		}
		if err != nil {
			return nil, fail(503, "storage", "Облако временно недоступно")
		}
		if len(m.Members) > 0 {
			return nil, fail(400, "busy", "У этого читателя своя семья")
		}
		if m.Family != "" && m.Family != u.Login {
			if o, err := a.st.load(m.Family); err == nil && contains(o.Members, m.Login) {
				return nil, fail(400, "busy", "Этот читатель уже в другой семье")
			}
		}
		m.Family = u.Login
		u.Members = append(u.Members, target)
		if err := a.st.save(m); err != nil {
			u.Members = without(u.Members, target)
			return nil, fail(503, "storage", "Облако временно недоступно")
		}
		if err := a.st.save(u); err != nil {
			return nil, fail(503, "storage", "Облако временно недоступно")
		}
		return a.familyView(u, now), nil
	case "remove":
		if target == "" {
			target = u.Login
		}
		if target == u.Login && u.Family != "" {
			owner, err := a.st.load(u.Family)
			if err == nil {
				owner.Members = without(owner.Members, u.Login)
				a.st.save(owner)
			}
			u.Family = ""
			a.st.save(u)
			return map[string]any{"ok": true}, nil
		}
		if !contains(u.Members, target) {
			return a.familyView(u, now), nil
		}
		u.Members = without(u.Members, target)
		if err := a.st.save(u); err != nil {
			return nil, fail(503, "storage", "Облако временно недоступно")
		}
		if m, err := a.st.load(target); err == nil && m.Family == u.Login {
			m.Family = ""
			a.st.save(m)
		}
		return a.familyView(u, now), nil
	}
	return nil, fail(400, "bad_request", "Неверный запрос")
}

func (a *App) giftsSeen(u *User) (any, *apiError) {
	changed := false
	for i := range u.Gifts {
		if !u.Gifts[i].Seen {
			u.Gifts[i].Seen = true
			changed = true
		}
	}
	if changed {
		a.st.save(u)
	}
	return map[string]any{"ok": true}, nil
}
