package main

import (
	"encoding/json"
	"net/http"
	"sync"
	"time"
)

var (
	apkInfo       = struct {
		sync.Mutex
		at   time.Time
		data map[string]any
	}{}
)

func (a *App) apkInfo() map[string]any {
	apkInfo.Lock()
	defer apkInfo.Unlock()
	if apkInfo.data != nil && time.Since(apkInfo.at) < time.Minute {
		return apkInfo.data
	}
	b, ok, err := a.st.s3.Get("public/apk/info.json")
	if err != nil || !ok {
		return apkInfo.data
	}
	var m map[string]any
	if json.Unmarshal(b, &m) == nil {
		apkInfo.data, apkInfo.at = m, time.Now()
	}
	return apkInfo.data
}

func (a *App) download(w http.ResponseWriter, r *http.Request, arch string) {
	if !a.limiter.allow("apk:"+clientIP(r), 20, time.Hour) {
		http.Error(w, "Слишком много скачиваний, попробуйте через час", 429)
		return
	}
	info := a.apkInfo()
	if info == nil {
		http.Error(w, "Файл пока не готов", 503)
		return
	}
	version, _ := info["version"].(string)
	name := "WikiFlerty-" + version + "-" + arch + ".apk"
	link := a.st.s3.PresignWith("GET", "public/apk/WikiFlerty-"+arch+".apk", linkLife, map[string]string{
		"response-content-disposition": `attachment; filename="` + name + `"`,
		"response-content-type":        "application/vnd.android.package-archive",
	})
	w.Header().Set("Cache-Control", "no-store")
	http.Redirect(w, r, link, http.StatusFound)
}
