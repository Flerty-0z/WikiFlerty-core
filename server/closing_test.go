package main

import (
	"net/http/httptest"
	"testing"
	"time"
)

func init() { closing = false }

func TestClosedRegisterAndPay(t *testing.T) {
	closing = true
	defer func() { closing = false }()
	a := &App{limiter: &Limiter{hits: map[string][]time.Time{}, fails: map[string][]time.Time{}}}
	if _, e := a.register(httptest.NewRequest("POST", "/v1/register", nil), "1.1.1.1"); e == nil || e.code != "closed" {
		t.Fatalf("register open: %+v", e)
	}
	if _, e := a.payCreate(httptest.NewRequest("POST", "/v1/pay/create", nil), &User{}); e == nil || e.code != "closed" {
		t.Fatalf("pay open: %+v", e)
	}
}
