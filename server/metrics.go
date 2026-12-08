package main

import (
	"encoding/json"
	"fmt"
	"net/http"
	"os"
	"path/filepath"
	"runtime"
	"sort"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"syscall"
	"time"
)

type metricStat struct {
	N     int64   `json:"n"`
	Err   int64   `json:"err"`
	Gone  int64   `json:"gone"`
	Limit int64   `json:"limited"`
	AvgMs float64 `json:"avgMs"`
	MaxMs int64   `json:"maxMs"`
	sum   time.Duration
}

type metricWindow struct {
	From  int64                  `json:"from"`
	To    int64                  `json:"to"`
	Paths map[string]*metricStat `json:"paths"`
	IPs   int                    `json:"ips"`
	ips   map[string]struct{}
	Bytes int64 `json:"bytesOut"`
}

type Metrics struct {
	mu       sync.Mutex
	start    time.Time
	cur      *metricWindow
	prev     *metricWindow
	total    map[string]*metricStat
	inflight int64
	waiting  int64
	polls    map[string]int
	minute   int64
	errs     [6]int64
	limited  [6]int64
	alertAt  map[string]time.Time
	heavy    int
}

func newWindow(now time.Time) *metricWindow {
	return &metricWindow{From: now.UnixMilli(), Paths: map[string]*metricStat{}, ips: map[string]struct{}{}}
}

func NewMetrics() *Metrics {
	now := time.Now()
	return &Metrics{start: now, cur: newWindow(now), total: map[string]*metricStat{}, polls: map[string]int{}, alertAt: map[string]time.Time{}}
}

func metricKey(r *http.Request) string {
	p := r.URL.Path
	if siteHost(r) && !strings.HasPrefix(p, "/v1/") {
		if strings.HasPrefix(p, "/download/") {
			return "site/download"
		}
		return "site"
	}
	parts := strings.Split(strings.TrimPrefix(p, "/v1/"), "/")
	if len(parts) == 0 || parts[0] == "" {
		return "other"
	}
	if parts[0] == "chat" && len(parts) > 1 {
		k := "chat/" + parts[1]
		if len(parts) > 2 && (parts[1] == "club" || parts[1] == "rate") {
			k += "/" + parts[2]
		}
		return k
	}
	if len(parts) > 1 && (parts[0] == "books" || parts[0] == "backup" || parts[0] == "family" || parts[0] == "pay") {
		return parts[0] + "/" + strings.SplitN(parts[1], "?", 2)[0]
	}
	return parts[0]
}

type countingWriter struct {
	http.ResponseWriter
	code  int
	bytes int64
}

func (w *countingWriter) WriteHeader(code int) {
	w.code = code
	w.ResponseWriter.WriteHeader(code)
}

func (w *countingWriter) Write(b []byte) (int, error) {
	if w.code == 0 {
		w.code = 200
	}
	n, err := w.ResponseWriter.Write(b)
	w.bytes += int64(n)
	return n, err
}

func (w *countingWriter) Unwrap() http.ResponseWriter { return w.ResponseWriter }

func (m *Metrics) Wrap(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		key := metricKey(r)
		long := key == "chat/poll" || key == "chat/wait"
		if strings.HasPrefix(key, "books/") || strings.HasPrefix(key, "backup/") || key == "site/download" {
			rc := http.NewResponseController(w)
			rc.SetWriteDeadline(time.Now().Add(20 * time.Minute))
			rc.SetReadDeadline(time.Now().Add(20 * time.Minute))
		}
		if long {
			ip := clientIP(r)
			m.mu.Lock()
			if m.polls[ip] >= 8 || atomic.LoadInt64(&m.waiting) >= 3000 {
				m.mu.Unlock()
				reply(w, 429, map[string]string{"error": "slow", "message": "Слишком много подключений, подожди минуту"})
				m.record(key, ip, 429, 0, 0)
				return
			}
			m.polls[ip]++
			m.mu.Unlock()
			defer func() {
				m.mu.Lock()
				if m.polls[ip]--; m.polls[ip] <= 0 {
					delete(m.polls, ip)
				}
				m.mu.Unlock()
			}()
			atomic.AddInt64(&m.waiting, 1)
			defer atomic.AddInt64(&m.waiting, -1)
		} else {
			atomic.AddInt64(&m.inflight, 1)
			defer atomic.AddInt64(&m.inflight, -1)
		}
		cw := &countingWriter{ResponseWriter: w}
		began := time.Now()
		next.ServeHTTP(cw, r)
		m.record(key, clientIP(r), cw.code, time.Since(began), cw.bytes)
	})
}

func (m *Metrics) record(key, ip string, code int, d time.Duration, bytes int64) {
	m.mu.Lock()
	defer m.mu.Unlock()
	now := time.Now()
	if now.Sub(time.UnixMilli(m.cur.From)) > 10*time.Minute {
		m.cur.To = now.UnixMilli()
		m.cur.IPs = len(m.cur.ips)
		m.prev = m.cur
		m.cur = newWindow(now)
	}
	slot := now.Unix() / 60
	if slot != m.minute {
		for i := m.minute + 1; i <= slot && i-m.minute <= 6; i++ {
			m.errs[i%6], m.limited[i%6] = 0, 0
		}
		m.minute = slot
	}
	if code >= 500 {
		m.errs[slot%6]++
	}
	if code == 429 && key != "other" {
		m.limited[slot%6]++
	}
	if m.cur.ips == nil {
		m.cur.ips = map[string]struct{}{}
	}
	if m.cur.Paths == nil {
		m.cur.Paths = map[string]*metricStat{}
	}
	m.cur.ips[ip] = struct{}{}
	m.cur.Bytes += bytes
	for _, set := range []map[string]*metricStat{m.cur.Paths, m.total} {
		s := set[key]
		if s == nil {
			s = &metricStat{}
			set[key] = s
		}
		s.N++
		s.sum += d
		if ms := d.Milliseconds(); ms > s.MaxMs {
			s.MaxMs = ms
		}
		if code >= 500 {
			s.Err++
		}
		if code == 0 {
			s.Gone++
		}
		if code == 429 {
			s.Limit++
		}
	}
}

func (m *Metrics) snapshot() map[string]any {
	m.mu.Lock()
	defer m.mu.Unlock()
	fill := func(paths map[string]*metricStat) []map[string]any {
		out := []map[string]any{}
		for k, s := range paths {
			avg := 0.0
			if s.N > 0 {
				avg = float64(s.sum.Milliseconds()) / float64(s.N)
			}
			out = append(out, map[string]any{"path": k, "n": s.N, "err": s.Err, "gone": s.Gone, "limited": s.Limit, "avgMs": int64(avg), "maxMs": s.MaxMs})
		}
		sort.Slice(out, func(i, j int) bool { return out[i]["n"].(int64) > out[j]["n"].(int64) })
		return out
	}
	win := func(w *metricWindow) map[string]any {
		if w == nil {
			return nil
		}
		ips := w.IPs
		if w.ips != nil && w.To == 0 {
			ips = len(w.ips)
		}
		return map[string]any{"from": time.UnixMilli(w.From).UTC().Format(time.RFC3339), "minutes": int(time.Since(time.UnixMilli(w.From)).Minutes()), "ips": ips, "mbOut": w.Bytes >> 20, "paths": fill(w.Paths)}
	}
	var mem runtime.MemStats
	runtime.ReadMemStats(&mem)
	return map[string]any{
		"at":         time.Now().UTC().Format(time.RFC3339),
		"uptimeMin":  int(time.Since(m.start).Minutes()),
		"goroutines": runtime.NumGoroutine(),
		"heapMB":     mem.HeapAlloc >> 20,
		"sysMB":      mem.Sys >> 20,
		"gcPauseMs":  mem.PauseTotalNs / 1e6,
		"inflight":   atomic.LoadInt64(&m.inflight),
		"longPolls":  atomic.LoadInt64(&m.waiting),
		"current":    win(m.cur),
		"previous":   win(m.prev),
		"total":      fill(m.total),
	}
}

func (m *Metrics) Run(alert func(string)) {
	path := filepath.Join(os.TempDir(), "wikiflerty-metrics.json")
	for range time.Tick(time.Minute) {
		b, _ := json.MarshalIndent(m.snapshot(), "", " ")
		os.WriteFile(path, b, 0600)
		if alert != nil {
			m.check(alert)
		}
	}
}

func (m *Metrics) recent() (errs, limited int64) {
	m.mu.Lock()
	defer m.mu.Unlock()
	slot := time.Now().Unix() / 60
	for i := int64(0); i < 5; i++ {
		k := slot - i
		if slot-m.minute > 5 || k > m.minute {
			continue
		}
		errs += m.errs[k%6]
		limited += m.limited[k%6]
	}
	return
}

func (m *Metrics) raise(alert func(string), kind, text string) {
	m.mu.Lock()
	last := m.alertAt[kind]
	ok := time.Since(last) > time.Hour
	if ok {
		m.alertAt[kind] = time.Now()
	}
	m.mu.Unlock()
	if ok {
		alert("Сервер WikiFlerty: " + text)
	}
}

func readNum(path string, field int) float64 {
	b, err := os.ReadFile(path)
	if err != nil {
		return -1
	}
	parts := strings.Fields(string(b))
	if field >= len(parts) {
		return -1
	}
	v, err := strconv.ParseFloat(parts[field], 64)
	if err != nil {
		return -1
	}
	return v
}

func memAvailableMB() float64 {
	b, err := os.ReadFile("/proc/meminfo")
	if err != nil {
		return -1
	}
	for _, line := range strings.Split(string(b), "\n") {
		if strings.HasPrefix(line, "MemAvailable:") {
			f := strings.Fields(line)
			if len(f) >= 2 {
				v, _ := strconv.ParseFloat(f[1], 64)
				return v / 1024
			}
		}
	}
	return -1
}

func (m *Metrics) check(alert func(string)) {
	errs, limited := m.recent()
	if errs >= 20 {
		m.raise(alert, "errs", fmt.Sprintf("%d ошибок за 5 минут", errs))
	}
	if limited >= 300 {
		m.raise(alert, "limited", fmt.Sprintf("%d запросов отклонено ограничителем за 5 минут — похоже на наплыв или атаку", limited))
	}
	if load := readNum("/proc/loadavg", 0); load > 2 {
		m.heavy++
		if m.heavy >= 3 {
			m.raise(alert, "load", fmt.Sprintf("высокая нагрузка на процессор уже 3 минуты (%.1f)", load))
		}
	} else {
		m.heavy = 0
	}
	if mem := memAvailableMB(); mem >= 0 && mem < 60 {
		m.raise(alert, "mem", fmt.Sprintf("мало свободной памяти: %.0f МБ", mem))
	}
	if n := atomic.LoadInt64(&m.waiting); n > 2000 {
		m.raise(alert, "polls", fmt.Sprintf("%d долгих подключений одновременно", n))
	}
	var fs syscall.Statfs_t
	if syscall.Statfs("/", &fs) == nil {
		if free := float64(fs.Bavail) * float64(fs.Bsize) / (1 << 20); free < 500 {
			m.raise(alert, "disk", fmt.Sprintf("на диске осталось %.0f МБ", free))
		}
	}
}
