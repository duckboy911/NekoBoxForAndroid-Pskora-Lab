package libcore

import (
	"context"
	"errors"
	"io"
	"net/http"
	"strings"
	"testing"
)

type exitRoundTrip func(*http.Request) (*http.Response, error)

func (f exitRoundTrip) RoundTrip(req *http.Request) (*http.Response, error) { return f(req) }

func TestExitIPUsesOnlyFixedEndpoint(t *testing.T) {
	for _, tc := range []struct {
		status int
		body   string
		ok     bool
	}{{200, `{}`, true}, {302, `{}`, false}, {429, `{}`, false}, {200, "", false}, {200, strings.Repeat("x", 32769), false}} {
		calls := 0
		result, err := fetchExitIP(context.Background(), exitRoundTrip(func(req *http.Request) (*http.Response, error) {
			calls++
			if req.URL.String() != "https://my.ippure.com/v1/info" || req.Method != http.MethodGet || req.Body != nil || req.UserAgent() != "" {
				t.Fatal("unexpected exit IP request")
			}
			return &http.Response{StatusCode: tc.status, Header: http.Header{"Location": {"https://example.invalid"}}, Body: io.NopCloser(strings.NewReader(tc.body))}, nil
		}))
		if (err == nil) != tc.ok || calls != 1 || tc.ok && string(result) != tc.body {
			t.Fatalf("status %d, length %d, calls %d, err %v", tc.status, len(tc.body), calls, err)
		}
	}
}

func TestExitIPNoFallback(t *testing.T) {
	b := new(BoxInstance)
	if _, err := b.CheckExitIP("", 1); err == nil {
		t.Fatal("missing proxy accepted")
	}
	_, err := fetchExitIP(context.Background(), exitRoundTrip(func(*http.Request) (*http.Response, error) {
		return nil, errors.New("private transport failure")
	}))
	if err != errExitIP {
		t.Fatal("transport error must be opaque")
	}
	ctx, cancel := context.WithCancel(context.Background())
	b.exitCancel, b.exitID = cancel, 2
	b.CancelExitIP(1)
	if ctx.Err() != nil {
		t.Fatal("old request cancelled newer check")
	}
	b.CancelExitIP(2)
	if ctx.Err() != context.Canceled {
		t.Fatal("exit IP request not cancelled")
	}
}
