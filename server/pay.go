package main

import (
	"crypto/md5"
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"html/template"
	"log"
	"net/http"
	"net/url"
	"os"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
)

const period = 30 * 24 * time.Hour

const yearPeriod = 365 * 24 * time.Hour

type Plan struct {
	ID    string
	Title string
	Limit int64
	Price int64
	Year  int64
	Seats int
}

var plans = map[string]Plan{
	"plus":   {"plus", "Облако+", 5 * gb, 79, 790, 1},
	"plus2":  {"plus2", "Облако++", 15 * gb, 149, 1490, 1},
	"family": {"family", "Семья", 30 * gb, 249, 2490, 4},
}

func (p Plan) cost(year bool) int64 {
	if year {
		return p.Year
	}
	return p.Price
}

func termText(year bool) string {
	if year {
		return "на год"
	}
	return "на 30 дней"
}

type Gift struct {
	From string `json:"from"`
	Plan string `json:"plan"`
	Year bool   `json:"year,omitempty"`
	Days int    `json:"days,omitempty"`
	Ref  bool   `json:"ref,omitempty"`
	At   int64  `json:"at"`
	Seen bool   `json:"seen,omitempty"`
}

type Robokassa struct {
	Login   string
	Pass1   string
	Pass2   string
	Test1   string
	Test2   string
	Hash    string
	Test    bool
	Testers map[string]bool
}

func robokassaFromEnv() *Robokassa {
	return &Robokassa{
		Login:   os.Getenv("ROBOKASSA_LOGIN"),
		Pass1:   os.Getenv("ROBOKASSA_PASS1"),
		Pass2:   os.Getenv("ROBOKASSA_PASS2"),
		Test1:   os.Getenv("ROBOKASSA_TEST1"),
		Test2:   os.Getenv("ROBOKASSA_TEST2"),
		Hash:    strings.ToLower(os.Getenv("ROBOKASSA_HASH")),
		Test:    os.Getenv("ROBOKASSA_TEST") == "1",
		Testers: testersFrom(os.Getenv("PAY_TESTERS")),
	}
}

func testersFrom(s string) map[string]bool {
	m := map[string]bool{}
	for _, v := range strings.Split(s, ",") {
		if v = strings.ToLower(strings.TrimSpace(v)); v != "" {
			m[v] = true
		}
	}
	return m
}

func (k *Robokassa) open(login string) bool {
	if !k.ready() {
		return false
	}
	return !k.Test || k.Testers[strings.ToLower(login)]
}

func (k *Robokassa) ready() bool {
	if k == nil || k.Login == "" {
		return false
	}
	if k.Test {
		return k.Test1 != "" && k.Test2 != ""
	}
	return k.Pass1 != "" && k.Pass2 != ""
}

func (k *Robokassa) sum(s string) string {
	if k.Hash == "md5" {
		h := md5.Sum([]byte(s))
		return hex.EncodeToString(h[:])
	}
	h := sha256.Sum256([]byte(s))
	return hex.EncodeToString(h[:])
}

func (k *Robokassa) pass1(test bool) string {
	if test {
		return k.Test1
	}
	return k.Pass1
}

func (k *Robokassa) pass2(test bool) string {
	if test {
		return k.Test2
	}
	return k.Pass2
}

type Order struct {
	Inv     int64  `json:"inv"`
	Login   string `json:"login"`
	Plan    string `json:"plan"`
	Price   int64  `json:"price"`
	Test    bool   `json:"test"`
	Created int64  `json:"created"`
	Paid    int64  `json:"paid"`
	Year    bool   `json:"year,omitempty"`
	To      string `json:"to,omitempty"`
}

func (o *Order) target() string {
	if o.To != "" {
		return o.To
	}
	return o.Login
}

func orderKey(inv int64) string { return "orders/" + strconv.FormatInt(inv, 10) + ".json" }

func (st *Store) loadOrder(inv int64) (*Order, error) {
	b, ok, err := st.s3.Get(orderKey(inv))
	if err != nil {
		return nil, err
	}
	if !ok {
		return nil, errNotFound
	}
	o := &Order{}
	if err := json.Unmarshal(b, o); err != nil {
		return nil, err
	}
	return o, nil
}

func (st *Store) saveOrder(o *Order) error {
	b, _ := json.Marshal(o)
	return st.s3.Put(orderKey(o.Inv), b)
}

func newInv() int64 {
	b := make([]byte, 4)
	rand.Read(b)
	return int64(binary.BigEndian.Uint32(b)&0x7fffffff) | 1<<20
}

func (u *User) active(now time.Time) (Plan, bool) {
	p, ok := plans[u.Paid]
	if !ok || u.Until <= now.UnixMilli() {
		return Plan{}, false
	}
	return p, true
}

func (u *User) Quota(now time.Time) int64 {
	if p, ok := u.active(now); ok && p.Limit > u.Limit {
		return p.Limit
	}
	return u.Limit
}

func (u *User) extend(p Plan, now time.Time, year bool) {
	start := now.UnixMilli()
	var carry int64
	if old, ok := u.active(now); ok {
		left := u.Until - start
		if old.ID == p.ID {
			carry = left
		} else {
			carry = left * old.Price / p.Price
		}
	}
	span := period
	if year {
		span = yearPeriod
	}
	u.Paid = p.ID
	u.Until = start + carry + span.Milliseconds()
	u.Trial = false
}

func (u *User) bonus(d time.Duration, now time.Time) {
	if _, ok := u.active(now); ok {
		u.Until += d.Milliseconds()
		return
	}
	u.Paid = "plus"
	u.Until = now.Add(d).UnixMilli()
}

func (a *App) markSupporter(u *User) {
	now := time.Now()
	if _, ok := u.active(now); !ok || u.Trial {
		return
	}
	if a.st.stats.Sup == nil {
		a.st.stats.Sup = map[string]int64{}
	}
	a.st.stats.Sup[u.Login] = u.Until
	a.st.saveStats()
	supCache.Lock()
	supCache.at = time.Time{}
	supCache.Unlock()
}

var supCache struct {
	sync.Mutex
	at   time.Time
	list []string
}

func (a *App) supporters() []string {
	supCache.Lock()
	if time.Since(supCache.at) < 2*time.Minute {
		list := supCache.list
		supCache.Unlock()
		return list
	}
	supCache.Unlock()
	now := time.Now()
	out := []string{}
	a.st.mu.Lock()
	for login, until := range a.st.stats.Sup {
		if until <= now.UnixMilli() {
			continue
		}
		u, err := a.st.load(login)
		if err != nil {
			continue
		}
		p, ok := u.active(now)
		if !ok || u.Trial {
			continue
		}
		out = append(out, login)
		if p.Seats > 1 {
			out = append(out, u.Members...)
		}
	}
	a.st.mu.Unlock()
	sort.Strings(out)
	supCache.Lock()
	supCache.at, supCache.list = now, out
	supCache.Unlock()
	return out
}

func (a *App) referral(u *User, now time.Time) {
	if u.Ref == "" || u.RefDone {
		return
	}
	u.RefDone = true
	inviter, err := a.st.load(u.Ref)
	if err != nil {
		return
	}
	month := now.Format("2006-01")
	if inviter.RefDay != month {
		inviter.RefDay, inviter.Refs = month, 0
	}
	u.bonus(refBonus, now)
	u.Gifts = append(u.Gifts, Gift{From: inviter.Login, Plan: "plus", At: now.UnixMilli(), Days: 7, Ref: true})
	if inviter.Refs < refPerMonth {
		inviter.Refs++
		inviter.bonus(refBonus, now)
		inviter.Gifts = append(inviter.Gifts, Gift{From: u.Login, Plan: "plus", At: now.UnixMilli(), Days: 7, Ref: true})
		if len(inviter.Gifts) > 20 {
			inviter.Gifts = inviter.Gifts[len(inviter.Gifts)-20:]
		}
		a.st.save(inviter)
	}
}

func receipt(p Plan, year bool) string {
	item := map[string]any{
		"name": "WikiFlerty: " + p.Title + " " + human(p.Limit) + " " + termText(year), "quantity": 1, "sum": p.cost(year),
		"tax": "none", "payment_method": "full_payment", "payment_object": "service",
	}
	b, _ := json.Marshal(map[string]any{"items": []any{item}})
	return url.QueryEscape(string(b))
}

func (a *App) payCreate(r *http.Request, u *User) (any, *apiError) {
	var b struct {
		Plan string `json:"plan"`
		Year bool   `json:"year"`
		To   string `json:"to"`
	}
	if e := decode(r, &b); e != nil {
		return nil, e
	}
	p, ok := plans[b.Plan]
	if !ok {
		return nil, fail(400, "bad_request", "Неизвестный тариф")
	}
	to := strings.ToLower(strings.TrimSpace(strings.TrimPrefix(strings.TrimSpace(b.To), "@")))
	if to == u.Login {
		to = ""
	}
	if to != "" {
		if !loginRe.MatchString(to) {
			return nil, fail(400, "login", "Такого логина нет")
		}
		if _, err := a.st.load(to); err == errNotFound {
			return nil, fail(404, "login", "Читателя с логином "+to+" нет")
		} else if err != nil {
			return nil, fail(503, "storage", "Облако временно недоступно")
		}
	}
	k := a.kassa
	if !k.open(u.Login) {
		return nil, fail(503, "pay_off", "Оплата откроется совсем скоро")
	}
	if !a.limiter.allow("pay:"+u.Login, 10, time.Hour) {
		return nil, fail(429, "slow", "Слишком много попыток оплаты, попробуй через час")
	}
	var o *Order
	for i := 0; i < 5; i++ {
		inv := newInv()
		if _, err := a.st.loadOrder(inv); err == errNotFound {
			o = &Order{Inv: inv, Login: u.Login, Plan: p.ID, Price: p.cost(b.Year), Test: k.Test, Created: time.Now().UnixMilli(), Year: b.Year, To: to}
			break
		} else if err != nil {
			return nil, fail(503, "storage", "Облако временно недоступно")
		}
	}
	if o == nil {
		return nil, fail(503, "storage", "Облако временно недоступно")
	}
	if err := a.st.saveOrder(o); err != nil {
		return nil, fail(503, "storage", "Облако временно недоступно")
	}
	out := strconv.FormatInt(o.Price, 10)
	inv := strconv.FormatInt(o.Inv, 10)
	rec := receipt(p, o.Year)
	desc := "WikiFlerty: " + p.Title + " " + termText(o.Year)
	if to != "" {
		desc += " в подарок " + to
	}
	q := url.Values{
		"MerchantLogin":  {k.Login},
		"OutSum":         {out},
		"InvId":          {inv},
		"Description":    {desc},
		"Receipt":        {rec},
		"Culture":        {"ru"},
		"Encoding":       {"utf-8"},
		"SignatureValue": {k.sum(k.Login + ":" + out + ":" + inv + ":" + rec + ":" + k.pass1(o.Test))},
	}
	if o.Test {
		q.Set("IsTest", "1")
	}
	return map[string]any{"url": "https://auth.robokassa.ru/Merchant/Index.aspx?" + q.Encode(), "inv": o.Inv}, nil
}

func (a *App) payResult(w http.ResponseWriter, r *http.Request) {
	r.Body = http.MaxBytesReader(w, r.Body, 64<<10)
	if err := r.ParseForm(); err != nil {
		http.Error(w, "bad request", 400)
		return
	}
	k := a.kassa
	outSum := r.Form.Get("OutSum")
	invText := r.Form.Get("InvId")
	sig := strings.ToLower(r.Form.Get("SignatureValue"))
	test := r.Form.Get("IsTest") == "1"
	inv, err := strconv.ParseInt(invText, 10, 64)
	if err != nil || k == nil || k.Login == "" || k.pass2(test) == "" {
		http.Error(w, "bad request", 400)
		return
	}
	want := k.sum(outSum + ":" + invText + ":" + k.pass2(test))
	if subtle.ConstantTimeCompare([]byte(sig), []byte(want)) != 1 {
		log.Println("pay: bad signature", invText)
		http.Error(w, "bad sign", 400)
		return
	}
	a.st.mu.Lock()
	defer a.st.mu.Unlock()
	o, err := a.st.loadOrder(inv)
	if err == errNotFound {
		http.Error(w, "unknown order", 404)
		return
	}
	if err != nil {
		http.Error(w, "storage", 503)
		return
	}
	if o.Paid != 0 {
		fmt.Fprintf(w, "OK%d", o.Inv)
		return
	}
	paid, _ := strconv.ParseFloat(outSum, 64)
	if test != o.Test || paid+0.001 < float64(o.Price) {
		log.Println("pay: mismatch", invText, outSum, test)
		http.Error(w, "mismatch", 400)
		return
	}
	p, ok := plans[o.Plan]
	if !ok {
		http.Error(w, "plan", 400)
		return
	}
	u, err := a.st.load(o.target())
	if err == errNotFound {
		o.Paid = time.Now().UnixMilli()
		a.st.saveOrder(o)
		a.notify(fmt.Sprintf("Оплата #%d на %d ₽ пришла, но аккаунт %s уже удалён. Нужен возврат.", o.Inv, o.Price, o.target()))
		fmt.Fprintf(w, "OK%d", o.Inv)
		return
	}
	if err != nil {
		http.Error(w, "storage", 503)
		return
	}
	prevPaid, prevUntil, prevGifts := u.Paid, u.Until, u.Gifts
	u.extend(p, time.Now(), o.Year)
	if o.To != "" {
		u.Gifts = append(u.Gifts, Gift{From: o.Login, Plan: p.ID, Year: o.Year, At: time.Now().UnixMilli()})
		if len(u.Gifts) > 20 {
			u.Gifts = u.Gifts[len(u.Gifts)-20:]
		}
	}
	if err := a.st.save(u); err != nil {
		u.Paid, u.Until, u.Gifts = prevPaid, prevUntil, prevGifts
		http.Error(w, "storage", 503)
		return
	}
	a.markSupporter(u)
	o.Paid = time.Now().UnixMilli()
	if err := a.st.saveOrder(o); err != nil {
		log.Println("pay: order save", err)
	}
	mark := ""
	if o.Test {
		mark = " (тест)"
	}
	if o.Year {
		mark += " за год"
	}
	if o.To != "" {
		mark += " в подарок от " + o.Login
	}
	a.notify(fmt.Sprintf("Оплата%s: %s — %s, %d ₽", mark, u.Login, p.Title, o.Price))
	fmt.Fprintf(w, "OK%d", o.Inv)
}

var okPage = template.Must(template.ParseFS(siteFiles, "site/ok.html"))

func (a *App) payOk(w http.ResponseWriter, r *http.Request) {
	data := struct {
		Plan string
		Grow string
		Wide bool
	}{"Тариф подключается", "больше места", false}
	q := r.URL.Query()
	out, invText, sig := q.Get("OutSum"), q.Get("InvId"), strings.ToLower(q.Get("SignatureValue"))
	k := a.kassa
	if inv, err := strconv.ParseInt(invText, 10, 64); err == nil && k != nil && sig != "" {
		valid := false
		for _, pass := range []string{k.Pass1, k.Test1} {
			if pass != "" && subtle.ConstantTimeCompare([]byte(sig), []byte(k.sum(out+":"+invText+":"+pass))) == 1 {
				valid = true
			}
		}
		if valid {
			a.st.mu.Lock()
			if o, err := a.st.loadOrder(inv); err == nil {
				if p, ok := plans[o.Plan]; ok {
					data.Plan = p.Title + " · " + human(p.Limit)
					data.Wide = p.ID != "plus"
					data.Grow = "+" + human(p.Limit)
					if o.To != "" {
						data.Plan += " · подарок для " + o.To
					}
					if u, err := a.st.load(o.target()); err == nil && p.Limit > u.Limit {
						data.Grow = "+" + human(p.Limit-u.Limit)
					}
					data.Grow = strings.Replace(data.Grow, ".", ",", 1)
					data.Plan = strings.Replace(data.Plan, ".", ",", 1)
				}
			}
			a.st.mu.Unlock()
		}
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	okPage.Execute(w, data)
}
