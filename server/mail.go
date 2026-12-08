package main

import (
	"crypto/rand"
	"crypto/tls"
	"encoding/base64"
	"fmt"
	"log"
	"math/big"
	"mime"
	"net"
	"net/http"
	"net/smtp"
	"os"
	"regexp"
	"strings"
	"time"
)

type Mailer interface {
	Send(to, subject, body string) error
}

type smtpMailer struct {
	host, port, user, pass, from string
}

func mailerFromEnv() Mailer {
	m := &smtpMailer{
		host: os.Getenv("SMTP_HOST"),
		port: os.Getenv("SMTP_PORT"),
		user: os.Getenv("SMTP_USER"),
		pass: os.Getenv("SMTP_PASS"),
		from: os.Getenv("SMTP_FROM"),
	}
	if m.host == "" || m.user == "" || m.pass == "" {
		return nil
	}
	if m.port == "" {
		m.port = "465"
	}
	if m.from == "" {
		m.from = m.user
	}
	return m
}

func (m *smtpMailer) Send(to, subject, body string) error {
	msg := "From: " + mime.QEncoding.Encode("utf-8", "WikiFlerty") + " <" + m.from + ">\r\n" +
		"To: " + to + "\r\n" +
		"Subject: " + mime.QEncoding.Encode("utf-8", subject) + "\r\n" +
		"MIME-Version: 1.0\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Transfer-Encoding: base64\r\n\r\n" +
		base64.StdEncoding.EncodeToString([]byte(body)) + "\r\n"
	addr := net.JoinHostPort(m.host, m.port)
	auth := smtp.PlainAuth("", m.user, m.pass, m.host)
	if m.port == "465" {
		conn, err := tls.DialWithDialer(&net.Dialer{Timeout: 15 * time.Second}, "tcp", addr, &tls.Config{ServerName: m.host})
		if err != nil {
			return err
		}
		conn.SetDeadline(time.Now().Add(30 * time.Second))
		c, err := smtp.NewClient(conn, m.host)
		if err != nil {
			conn.Close()
			return err
		}
		defer c.Close()
		if err := c.Auth(auth); err != nil {
			return err
		}
		if err := c.Mail(m.from); err != nil {
			return err
		}
		if err := c.Rcpt(to); err != nil {
			return err
		}
		w, err := c.Data()
		if err != nil {
			return err
		}
		if _, err := w.Write([]byte(msg)); err != nil {
			return err
		}
		if err := w.Close(); err != nil {
			return err
		}
		return c.Quit()
	}
	return smtp.SendMail(addr, auth, m.from, []string{to}, []byte(msg))
}

var emailRe = regexp.MustCompile(`^[^@\s]{1,64}@[^@\s]+\.[^@\s]{2,}$`)

type MailCode struct {
	Hash    string `json:"hash"`
	Salt    string `json:"salt"`
	Email   string `json:"email"`
	Kind    string `json:"kind"`
	Expires int64  `json:"expires"`
	Tries   int    `json:"tries"`
}

func sixDigits() string {
	n, _ := rand.Int(rand.Reader, big.NewInt(1000000))
	return fmt.Sprintf("%06d", n.Int64())
}

func maskEmail(e string) string {
	at := strings.LastIndex(e, "@")
	if at < 1 {
		return e
	}
	name := []rune(e[:at])
	keep := 1
	if len(name) > 4 {
		keep = 2
	}
	return string(name[:keep]) + strings.Repeat("•", len(name)-keep) + e[at:]
}

func (a *App) sendCode(u *User, email, kind string) *apiError {
	if a.mailer == nil {
		return fail(503, "mail_off", "Письма пока не отправляются, попробуй позже")
	}
	if !a.limiter.allow("mail:"+u.Login, 5, time.Hour) || !a.limiter.allow("mailto:"+email, 5, time.Hour) {
		return fail(429, "slow", "Слишком много писем, попробуй через час")
	}
	code := sixDigits()
	salt := randomHex(8)
	u.Code = &MailCode{Hash: hashSecret(code, salt), Salt: salt, Email: email, Kind: kind, Expires: time.Now().Add(15 * time.Minute).UnixMilli()}
	if err := a.st.save(u); err != nil {
		return fail(503, "storage", "Облако временно недоступно")
	}
	subject, what := "Код подтверждения почты", "подтверждения почты"
	if kind == "reset" {
		subject, what = "Код для нового пароля", "входа с новым паролем"
	}
	body := "Привет, " + u.Login + "!\n\nТвой код для " + what + " в WikiFlerty: " + code + "\n\nКод действует 15 минут. Если ты ничего не запрашивал(а), просто не обращай внимания на это письмо.\n\nWikiFlerty"
	start := time.Now()
	done := make(chan error, 1)
	go func() { done <- a.mailer.Send(email, subject, body) }()
	select {
	case err := <-done:
		if err != nil {
			log.Printf("mail %s %s failed after %s: %v", kind, maskEmail(email), time.Since(start).Round(time.Millisecond), err)
			a.notify("Письмо на " + maskEmail(email) + " не отправилось: " + err.Error())
			return fail(502, "mail_send", "Письмо не отправилось. Проверь адрес почты или попробуй через пару минут")
		}
		log.Printf("mail %s %s sent in %s", kind, maskEmail(email), time.Since(start).Round(time.Millisecond))
	case <-time.After(20 * time.Second):
		log.Printf("mail %s %s still sending after 20s", kind, maskEmail(email))
	}
	return nil
}

func (a *App) checkCode(u *User, code, kind string) *apiError {
	c := u.Code
	if c == nil || c.Kind != kind || time.Now().UnixMilli() > c.Expires {
		return fail(403, "expired", "Код устарел, запроси новый")
	}
	if c.Tries >= 5 {
		u.Code = nil
		a.st.save(u)
		return fail(403, "expired", "Слишком много попыток, запроси новый код")
	}
	if !sameHash(strings.TrimSpace(code), c.Salt, c.Hash) {
		c.Tries++
		a.st.save(u)
		return fail(403, "wrong", "Неверный код")
	}
	return nil
}

func (a *App) emailOp(r *http.Request, u *User) (any, *apiError) {
	var b struct {
		Op    string `json:"op"`
		Email string `json:"email"`
		Code  string `json:"code"`
	}
	if e := decode(r, &b); e != nil {
		return nil, e
	}
	switch b.Op {
	case "set":
		email := strings.ToLower(strings.TrimSpace(b.Email))
		if !emailRe.MatchString(email) || len(email) > 120 {
			return nil, fail(400, "email", "Проверь адрес почты")
		}
		if e := a.sendCode(u, email, "verify"); e != nil {
			return nil, e
		}
		return map[string]any{"sent": maskEmail(email)}, nil
	case "confirm":
		if e := a.checkCode(u, b.Code, "verify"); e != nil {
			return nil, e
		}
		u.Email = u.Code.Email
		u.Code = nil
		if err := a.st.save(u); err != nil {
			return nil, fail(503, "storage", "Облако временно недоступно")
		}
		return a.view(u), nil
	case "remove":
		u.Email = ""
		u.Code = nil
		a.st.save(u)
		return a.view(u), nil
	}
	return nil, fail(400, "bad_request", "Неверный запрос")
}

func (a *App) reset(r *http.Request, ip string) (any, *apiError) {
	if !a.limiter.allow("auth:"+ip, 20, 10*time.Minute) {
		return nil, fail(429, "slow", "Слишком много попыток, подожди 10 минут")
	}
	var b struct {
		Op       string `json:"op"`
		Login    string `json:"login"`
		Code     string `json:"code"`
		Password string `json:"password"`
	}
	if e := decode(r, &b); e != nil {
		return nil, e
	}
	login := strings.ToLower(strings.TrimSpace(strings.TrimPrefix(strings.TrimSpace(b.Login), "@")))
	u, err := a.st.load(login)
	if err != nil && err != errNotFound {
		return nil, fail(503, "storage", "Облако временно недоступно")
	}
	switch b.Op {
	case "start":
		if err == errNotFound || u.Email == "" {
			return nil, fail(404, "no_email", "К этому логину не привязана почта. Войди по коду восстановления")
		}
		if e := a.sendCode(u, u.Email, "reset"); e != nil {
			return nil, e
		}
		return map[string]any{"sent": maskEmail(u.Email)}, nil
	case "finish":
		if err == errNotFound {
			return nil, fail(403, "wrong", "Неверный код")
		}
		if a.limiter.locked("login:" + login) {
			return nil, fail(429, "locked", "Слишком много неверных попыток, подожди 15 минут")
		}
		if e := validPassword(b.Password); e != nil {
			return nil, e
		}
		if e := a.checkCode(u, b.Code, "reset"); e != nil {
			a.limiter.failed("login:" + login)
			return nil, e
		}
		a.limiter.clear("login:" + login)
		a.st.revokeAll(u, "")
		u.Code = nil
		u.Salt = randomHex(16)
		u.Hash = hashSecret(b.Password, u.Salt)
		token, err := a.st.issue(u)
		if err == nil {
			err = a.st.save(u)
		}
		if err != nil {
			return nil, fail(503, "storage", "Облако временно недоступно")
		}
		return map[string]any{"token": token, "sync": u.Sync, "account": a.view(u)}, nil
	}
	return nil, fail(400, "bad_request", "Неверный запрос")
}
