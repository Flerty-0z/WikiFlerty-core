package main

import (
	"encoding/json"
	"log"
)

const statsLimit = 900 << 10

var statsWindows = map[string]bool{
	"reading": true, "year": true, "goals": true, "streak": true, "minutes": true, "heatmap": true,
	"status": true, "ratings": true, "themes": true, "tiles": true, "achievements": true, "top": true,
}

func statsKey(login string) string { return "chat/stats/" + login + ".json" }

func (c *Chat) warmStats(login string) {
	if login == "" || len(login) > 64 {
		return
	}
	c.mu.Lock()
	_, have := c.stats[login]
	miss := c.statsMiss[login]
	_, member := c.members[login]
	c.mu.Unlock()
	if have || miss || !member || c.s3 == nil {
		return
	}
	b, ok, err := c.s3.Get(statsKey(login))
	if err != nil {
		log.Println("stats load", login, err)
		return
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	if _, have := c.stats[login]; have {
		return
	}
	if ok && json.Valid(b) {
		c.stats[login] = b
	} else {
		c.statsMiss[login] = true
	}
}

func filterStats(raw json.RawMessage, hide map[string]bool) map[string]json.RawMessage {
	var m map[string]json.RawMessage
	if json.Unmarshal(raw, &m) != nil {
		return nil
	}
	shown := func(keys ...string) bool {
		for _, k := range keys {
			if !hide[k] {
				return true
			}
		}
		return false
	}
	if hide["goals"] {
		delete(m, "goals")
	}
	if hide["streak"] {
		delete(m, "freeze")
	}
	if hide["achievements"] {
		delete(m, "achv")
	}
	if !shown("heatmap", "top", "year") {
		delete(m, "dayBooks")
	}
	if !shown("goals", "streak", "minutes", "heatmap", "tiles", "year", "top") {
		delete(m, "days")
		delete(m, "dayBooks")
	}
	if !shown("goals", "status", "ratings", "themes", "top", "heatmap", "year") {
		delete(m, "books")
		delete(m, "news")
	} else if hide["ratings"] || hide["themes"] {
		var books []map[string]json.RawMessage
		if b, ok := m["books"]; ok && json.Unmarshal(b, &books) == nil {
			for _, x := range books {
				if hide["ratings"] {
					delete(x, "r")
					delete(x, "ra")
				}
				if hide["themes"] {
					delete(x, "se")
					delete(x, "tg")
				}
			}
			if out, err := json.Marshal(books); err == nil {
				m["books"] = out
			}
		}
	}
	return m
}
