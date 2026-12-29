package libcore

import (
	"context"
	"errors"
	"io"
	"libcore/device"
	"net"
	"net/http"
	"time"

	"github.com/sagernet/sing-box/adapter"
	C "github.com/sagernet/sing-box/constant"
	M "github.com/sagernet/sing/common/metadata"
)

var errExitIP = errors.New("exit IP unavailable")

func (b *BoxInstance) exitOutbound(tag string) adapter.Outbound {
	if b.state != 1 || b.Box == nil || tag == "" {
		return nil
	}
	active := b.Outbound().Default()
	if active == nil {
		return nil
	}
	if b.selector != nil && active == b.selector {
		if b.selector.Now() != tag {
			return nil
		}
	} else if active.Tag() != tag {
		return nil
	}
	target, ok := b.Outbound().Outbound(tag)
	if !ok {
		return nil
	}
	switch target.Type() {
	case C.TypeDirect, C.TypeBlock, C.TypeDNS, C.TypeSelector, C.TypeURLTest:
		return nil
	}
	return target
}

func (b *BoxInstance) CheckExitIP(tag string, requestID int64) (body []byte, err error) {
	defer device.DeferPanicToError("CheckExitIP", func(error) { err = errExitIP })
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	target := func() adapter.Outbound {
		b.access.Lock()
		defer b.access.Unlock()
		if b.exitCancel != nil {
			return nil
		}
		out := b.exitOutbound(tag)
		if out != nil {
			b.exitID, b.exitCancel = requestID, cancel
		}
		return out
	}()
	if target == nil {
		return nil, errExitIP
	}
	defer b.CancelExitIP(requestID)
	// Pin the selected outbound: re-reading the default selector at dial time can switch exits.
	transport := &http.Transport{
		DisableKeepAlives: true,
		DialContext: func(ctx context.Context, network, addr string) (net.Conn, error) {
			return target.DialContext(ctx, network, M.ParseSocksaddr(addr))
		},
	}
	return fetchExitIP(ctx, transport)
}

func (b *BoxInstance) CancelExitIP(requestID int64) {
	b.access.Lock()
	defer b.access.Unlock()
	if b.exitID == requestID && b.exitCancel != nil {
		b.exitCancel()
		b.exitCancel = nil
	}
}

func fetchExitIP(ctx context.Context, transport http.RoundTripper) ([]byte, error) {
	const maxSize = 32 << 10
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, "https://my.ippure.com/v1/info", nil)
	if err != nil {
		return nil, errExitIP
	}
	req.Header.Set("Accept", "application/json")
	req.Header.Set("User-Agent", "")
	// A single round trip never follows redirects or consults the system proxy.
	res, err := transport.RoundTrip(req)
	if err != nil {
		return nil, errExitIP
	}
	defer res.Body.Close()
	if res.StatusCode != http.StatusOK || res.ContentLength > maxSize {
		return nil, errExitIP
	}
	body, err := io.ReadAll(io.LimitReader(res.Body, maxSize+1))
	if err != nil || len(body) == 0 || len(body) > maxSize {
		return nil, errExitIP
	}
	return body, nil
}
