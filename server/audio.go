package main

import (
	"encoding/json"
	"net/http"
	"sort"
)

const audioShelfMax = 512 << 10

type audioShelf struct {
	Books map[string]json.RawMessage `json:"books"`
	At    map[string]int64           `json:"at"`
}

func audioKey(u *User) string { return "audio/" + u.ID + ".json" }

func (a *App) audioLoad(u *User) (*audioShelf, *apiError) {
	sh := &audioShelf{Books: map[string]json.RawMessage{}, At: map[string]int64{}}
	b, ok, err := a.st.s3.Get(audioKey(u))
	if err != nil {
		return nil, fail(503, "storage", "Облако временно недоступно")
	}
	if ok {
		json.Unmarshal(b, sh)
		if sh.Books == nil {
			sh.Books = map[string]json.RawMessage{}
		}
		if sh.At == nil {
			sh.At = map[string]int64{}
		}
	}
	return sh, nil
}

func (a *App) audioList(u *User) (any, *apiError) {
	sh, e := a.audioLoad(u)
	if e != nil {
		return nil, e
	}
	ids := make([]string, 0, len(sh.Books))
	for id := range sh.Books {
		ids = append(ids, id)
	}
	sort.Slice(ids, func(i, j int) bool { return sh.At[ids[i]] > sh.At[ids[j]] })
	list := []json.RawMessage{}
	for _, id := range ids {
		list = append(list, sh.Books[id])
	}
	return map[string]any{"books": list}, nil
}

func (a *App) audioPut(r *http.Request, u *User) (any, *apiError) {
	r.Body = http.MaxBytesReader(nil, r.Body, 128<<10)
	var b struct {
		ID   string          `json:"id"`
		At   int64           `json:"at"`
		Book json.RawMessage `json:"book"`
	}
	if err := json.NewDecoder(r.Body).Decode(&b); err != nil || len(b.ID) < 8 || len(b.ID) > 64 || len(b.Book) < 2 || !json.Valid(b.Book) {
		return nil, fail(400, "bad_request", "Неверный запрос")
	}
	sh, e := a.audioLoad(u)
	if e != nil {
		return nil, e
	}
	if old, ok := sh.At[b.ID]; ok && old > b.At {
		return map[string]any{"ok": true, "book": sh.Books[b.ID], "at": old}, nil
	}
	sh.Books[b.ID] = b.Book
	sh.At[b.ID] = b.At
	out, _ := json.Marshal(sh)
	if len(out) > audioShelfMax {
		return nil, fail(413, "too_big", "Слишком много аудиокниг в облаке")
	}
	if err := a.st.s3.Put(audioKey(u), out); err != nil {
		return nil, fail(503, "storage", "Облако временно недоступно")
	}
	return map[string]any{"ok": true, "at": b.At}, nil
}

func (a *App) audioDelete(r *http.Request, u *User) (any, *apiError) {
	var b struct {
		ID string `json:"id"`
	}
	if e := decode(r, &b); e != nil {
		return nil, e
	}
	sh, e := a.audioLoad(u)
	if e != nil {
		return nil, e
	}
	delete(sh.Books, b.ID)
	delete(sh.At, b.ID)
	out, _ := json.Marshal(sh)
	if err := a.st.s3.Put(audioKey(u), out); err != nil {
		return nil, fail(503, "storage", "Облако временно недоступно")
	}
	return map[string]any{"ok": true}, nil
}
