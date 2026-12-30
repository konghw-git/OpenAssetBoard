package api

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/konghw-git/OpenAssetBoard/server/internal/auth"
	"github.com/konghw-git/OpenAssetBoard/server/internal/store"
)

type testClock struct {
	mu sync.Mutex
	t  time.Time
}

func (c *testClock) Now() time.Time {
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.t
}

func (c *testClock) Advance(d time.Duration) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.t = c.t.Add(d)
}

type testEnv struct {
	t      *testing.T
	store  *store.Store
	server *Server
	http   *httptest.Server
	clock  *testClock
	hasher *auth.Hasher
}

func newTestEnv(t *testing.T, configure func(*Config)) *testEnv {
	t.Helper()
	st, err := store.Open(filepath.Join(t.TempDir(), "test.db"), store.Options{History: 10})
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { st.Close() })
	clock := &testClock{t: time.Date(2026, 10, 27, 12, 0, 0, 0, time.UTC)}
	hasher := auth.NewHasherWithParams(8*1024, 1, 1)
	cfg := Config{
		Store:          st,
		Hasher:         hasher,
		AccessTTL:      15 * time.Minute,
		RefreshTTL:     30 * 24 * time.Hour,
		MaxBlobBytes:   1 << 20,
		Now:            clock.Now,
		Logger:         slog.New(slog.NewTextHandler(io.Discard, nil)),
		Version:        "test",
		LoginWindow:    5 * time.Minute,
		LoginIPLimit:   5,
		LoginUserLimit: 5,
	}
	if configure != nil {
		configure(&cfg)
	}
	server, err := New(cfg)
	if err != nil {
		t.Fatal(err)
	}
	hs := httptest.NewServer(server.Handler())
	t.Cleanup(hs.Close)
	return &testEnv{t: t, store: st, server: server, http: hs, clock: clock, hasher: hasher}
}

type response struct {
	status int
	header http.Header
	body   []byte
}

func (e *testEnv) do(method, path string, body []byte, headers map[string]string) response {
	e.t.Helper()
	req, err := http.NewRequest(method, e.http.URL+path, bytes.NewReader(body))
	if err != nil {
		e.t.Fatal(err)
	}
	for k, v := range headers {
		req.Header.Set(k, v)
	}
	resp, err := e.http.Client().Do(req)
	if err != nil {
		e.t.Fatal(err)
	}
	defer resp.Body.Close()
	b, err := io.ReadAll(resp.Body)
	if err != nil {
		e.t.Fatal(err)
	}
	return response{status: resp.StatusCode, header: resp.Header, body: b}
}

func (e *testEnv) createUser(username, password string) store.User {
	e.t.Helper()
	hash, err := e.hasher.Hash(password)
	if err != nil {
		e.t.Fatal(err)
	}
	user, err := e.store.CreateUser(context.Background(), username, hash, e.clock.Now())
	if err != nil {
		e.t.Fatal(err)
	}
	return user
}

func (e *testEnv) tryLogin(username, password string) response {
	e.t.Helper()
	body, _ := json.Marshal(loginRequest{Username: username, Password: password})
	return e.do(http.MethodPost, "/v1/auth/login", body, map[string]string{"Content-Type": "application/json"})
}

func (e *testEnv) login(username, password string) (access, refresh string) {
	e.t.Helper()
	r := e.tryLogin(username, password)
	if r.status != http.StatusOK {
		e.t.Fatalf("login %s: status %d body %s", username, r.status, r.body)
	}
	var tr tokenResponse
	decodeBody(e.t, r, &tr)
	if tr.AccessToken == "" || tr.RefreshToken == "" {
		e.t.Fatalf("login returned empty tokens: %s", r.body)
	}
	return tr.AccessToken, tr.RefreshToken
}

func (e *testEnv) put(access string, base int64, body string, contentHash string) response {
	e.t.Helper()
	headers := map[string]string{
		"Authorization": "Bearer " + access,
		"Content-Type":  "application/json",
	}
	if base >= 0 {
		headers["If-Match"] = strconv.FormatInt(base, 10)
	}
	if contentHash != "" {
		headers["X-Content-Hash"] = contentHash
	}
	return e.do(http.MethodPut, "/v1/sync", []byte(body), headers)
}

func (e *testEnv) get(access, path string, extra map[string]string) response {
	e.t.Helper()
	headers := map[string]string{"Authorization": "Bearer " + access}
	for k, v := range extra {
		headers[k] = v
	}
	return e.do(http.MethodGet, path, nil, headers)
}

func decodeBody(t *testing.T, r response, dst any) {
	t.Helper()
	if err := json.Unmarshal(r.body, dst); err != nil {
		t.Fatalf("decode %s: %v", r.body, err)
	}
}

func backupBody(marker string) string {
	return fmt.Sprintf(`{"formatVersion":14,"schemaVersion":13,"exportedAt":1,"marker":%q}`, marker)
}

// ---------------------------------------------------------------- tests

func TestHealthz(t *testing.T) {
	e := newTestEnv(t, nil)
	r := e.do(http.MethodGet, "/healthz", nil, nil)
	if r.status != http.StatusOK {
		t.Fatalf("status = %d", r.status)
	}
	var body map[string]string
	decodeBody(t, r, &body)
	if body["status"] != "ok" || body["version"] != "test" {
		t.Fatalf("body = %v", body)
	}
	if r.header.Get("X-Content-Type-Options") != "nosniff" || r.header.Get("Cache-Control") != "no-store" {
		t.Fatalf("security headers missing: %v", r.header)
	}
}

func TestLoginAndMe(t *testing.T) {
	e := newTestEnv(t, nil)
	user := e.createUser("alice", "password123")
	access, refresh := e.login("alice", "password123")
	if access == "" || refresh == "" {
		t.Fatal("empty tokens")
	}
	r := e.get(access, "/v1/me", nil)
	if r.status != http.StatusOK {
		t.Fatalf("me status = %d body %s", r.status, r.body)
	}
	var me userDTO
	decodeBody(t, r, &me)
	if me.ID != user.ID || me.Username != "alice" {
		t.Fatalf("me = %+v", me)
	}
}

func TestLoginRejectsBadCredentials(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	for _, tc := range []struct{ user, pass string }{
		{"alice", "wrong-password"},
		{"nobody", "password123"},
		{"alice", "short"},
	} {
		if r := e.tryLogin(tc.user, tc.pass); r.status != http.StatusUnauthorized {
			t.Fatalf("login(%q,%q) status = %d body %s", tc.user, tc.pass, r.status, r.body)
		}
	}
}

func TestLoginIsRateLimited(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("bob", "password123")
	for i := 0; i < 5; i++ {
		if r := e.tryLogin("bob", "wrong"); r.status != http.StatusUnauthorized {
			t.Fatalf("attempt %d status = %d", i+1, r.status)
		}
	}
	r := e.tryLogin("bob", "wrong")
	if r.status != http.StatusTooManyRequests {
		t.Fatalf("sixth attempt status = %d, want 429", r.status)
	}
	if r.header.Get("Retry-After") == "" {
		t.Fatal("missing Retry-After")
	}
	// The correct password is locked out too until the window passes.
	if r := e.tryLogin("bob", "password123"); r.status != http.StatusTooManyRequests {
		t.Fatalf("correct password while limited = %d", r.status)
	}
	e.clock.Advance(6 * time.Minute)
	if r := e.tryLogin("bob", "password123"); r.status != http.StatusOK {
		t.Fatalf("after window = %d body %s", r.status, r.body)
	}
}

func TestLoginFailuresFromAnotherIPDoNotLockAccount(t *testing.T) {
	e := newTestEnv(t, func(c *Config) { c.TrustProxy = true; c.LoginIPLimit = 100 })
	e.createUser("alice", "password123")
	body := []byte(`{"username":"alice","password":"wrong-password"}`)
	for i := 0; i < 5; i++ {
		r := e.do("POST", "/v1/auth/login", body, map[string]string{"X-Forwarded-For": "192.0.2.1"})
		if r.status != http.StatusUnauthorized {
			t.Fatalf("attempt %d: %d", i, r.status)
		}
	}
	r := e.do("POST", "/v1/auth/login", []byte(`{"username":"alice","password":"password123"}`), map[string]string{"X-Forwarded-For": "192.0.2.2"})
	if r.status != http.StatusOK {
		t.Fatalf("login from another IP = %d", r.status)
	}
}

func TestAccessTokenExpires(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")
	e.clock.Advance(16 * time.Minute)
	if r := e.get(access, "/v1/me", nil); r.status != http.StatusUnauthorized {
		t.Fatalf("expired token status = %d", r.status)
	}
}

func TestRefreshRotatesAndReuseRevokesFamily(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	_, refresh1 := e.login("alice", "password123")

	body, _ := json.Marshal(refreshRequest{RefreshToken: refresh1})
	r := e.do(http.MethodPost, "/v1/auth/refresh", body, nil)
	if r.status != http.StatusOK {
		t.Fatalf("refresh status = %d body %s", r.status, r.body)
	}
	var tr tokenResponse
	decodeBody(t, r, &tr)
	refresh2 := tr.RefreshToken
	if refresh2 == refresh1 || tr.AccessToken == "" {
		t.Fatal("refresh did not rotate")
	}

	// Replaying the consumed token must fail and kill the family.
	if r := e.refreshWith(refresh1); r.status != http.StatusUnauthorized {
		t.Fatalf("replayed refresh status = %d", r.status)
	}
	if r := e.refreshWith(refresh2); r.status != http.StatusUnauthorized {
		t.Fatalf("token from the revoked family status = %d", r.status)
	}
}

func (e *testEnv) refreshWith(token string) response {
	e.t.Helper()
	body, _ := json.Marshal(refreshRequest{RefreshToken: token})
	return e.do(http.MethodPost, "/v1/auth/refresh", body, nil)
}

func (e *testEnv) changePassword(access, oldPassword, newPassword string) response {
	e.t.Helper()
	body, _ := json.Marshal(changePasswordRequest{OldPassword: oldPassword, NewPassword: newPassword})
	return e.do(http.MethodPost, "/v1/auth/password", body, map[string]string{
		"Authorization": "Bearer " + access,
		"Content-Type":  "application/json",
	})
}

func TestChangePasswordRevokesEveryOtherSession(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	accessA, refreshA := e.login("alice", "password123")
	// A second device already signed in.
	accessB, refreshB := e.login("alice", "password123")

	r := e.changePassword(accessA, "password123", "new-password-456")
	if r.status != http.StatusOK {
		t.Fatalf("change status = %d body %s", r.status, r.body)
	}
	var tr tokenResponse
	decodeBody(t, r, &tr)
	if tr.AccessToken == "" || tr.RefreshToken == "" || tr.User.Username != "alice" {
		t.Fatalf("change response = %+v", tr)
	}

	// Both old sessions are gone, including the one that made the change.
	if r := e.get(accessA, "/v1/me", nil); r.status != http.StatusUnauthorized {
		t.Fatalf("old access A = %d", r.status)
	}
	if r := e.refreshWith(refreshA); r.status != http.StatusUnauthorized {
		t.Fatalf("old refresh A = %d", r.status)
	}
	if r := e.get(accessB, "/v1/me", nil); r.status != http.StatusUnauthorized {
		t.Fatalf("old access B = %d", r.status)
	}
	if r := e.refreshWith(refreshB); r.status != http.StatusUnauthorized {
		t.Fatalf("old refresh B = %d", r.status)
	}

	// The pair returned by the change keeps this device signed in.
	if r := e.get(tr.AccessToken, "/v1/me", nil); r.status != http.StatusOK {
		t.Fatalf("new access = %d body %s", r.status, r.body)
	}
	if r := e.refreshWith(tr.RefreshToken); r.status != http.StatusOK {
		t.Fatalf("new refresh = %d body %s", r.status, r.body)
	}

	// The old password no longer works; the new one does.
	if r := e.tryLogin("alice", "password123"); r.status != http.StatusUnauthorized {
		t.Fatalf("login with old password = %d", r.status)
	}
	if r := e.tryLogin("alice", "new-password-456"); r.status != http.StatusOK {
		t.Fatalf("login with new password = %d body %s", r.status, r.body)
	}
}

func TestChangePasswordRejectsAWrongOldPassword(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")

	r := e.changePassword(access, "not-the-password", "new-password-456")
	if r.status != http.StatusUnauthorized {
		t.Fatalf("status = %d body %s", r.status, r.body)
	}
	var envelope errorEnvelope
	decodeBody(t, r, &envelope)
	if envelope.Error.Code != "invalid_old_password" {
		t.Fatalf("code = %q", envelope.Error.Code)
	}
	// A wrong old password does not end the session and does not change the password.
	if r := e.get(access, "/v1/me", nil); r.status != http.StatusOK {
		t.Fatalf("status after wrong old password = %d", r.status)
	}
	if r := e.tryLogin("alice", "password123"); r.status != http.StatusOK {
		t.Fatalf("old password no longer works: %d", r.status)
	}
}

func TestChangePasswordValidatesTheNewOne(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")

	for _, tc := range []struct {
		name   string
		newPw  string
		status int
		code   string
	}{
		{"too short", "short", http.StatusBadRequest, "invalid_password"},
		{"same as old", "password123", http.StatusBadRequest, "same_password"},
	} {
		r := e.changePassword(access, "password123", tc.newPw)
		if r.status != tc.status {
			t.Fatalf("%s status = %d body %s", tc.name, r.status, r.body)
		}
		var envelope errorEnvelope
		decodeBody(t, r, &envelope)
		if envelope.Error.Code != tc.code {
			t.Fatalf("%s code = %q", tc.name, envelope.Error.Code)
		}
	}
}

func TestChangePasswordIsRateLimited(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")

	for i := 0; i < 5; i++ {
		if r := e.changePassword(access, "wrong-old", "new-password-456"); r.status != http.StatusUnauthorized {
			t.Fatalf("attempt %d status = %d", i+1, r.status)
		}
	}
	r := e.changePassword(access, "wrong-old", "new-password-456")
	if r.status != http.StatusTooManyRequests || r.header.Get("Retry-After") == "" {
		t.Fatalf("sixth attempt = %d, headers %v", r.status, r.header)
	}
	// The correct old password is locked out too until the window passes.
	if r := e.changePassword(access, "password123", "new-password-456"); r.status != http.StatusTooManyRequests {
		t.Fatalf("correct old password while limited = %d", r.status)
	}
	e.clock.Advance(6 * time.Minute)
	if r := e.changePassword(access, "password123", "new-password-456"); r.status != http.StatusOK {
		t.Fatalf("after window = %d body %s", r.status, r.body)
	}
}

func TestChangePasswordRequiresAuth(t *testing.T) {
	e := newTestEnv(t, nil)
	body, _ := json.Marshal(changePasswordRequest{OldPassword: "password123", NewPassword: "new-password-456"})
	if r := e.do(http.MethodPost, "/v1/auth/password", body, nil); r.status != http.StatusUnauthorized {
		t.Fatalf("without token = %d", r.status)
	}
}

func TestLogoutRevokesFamily(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	_, refresh := e.login("alice", "password123")
	body, _ := json.Marshal(refreshRequest{RefreshToken: refresh})
	if r := e.do(http.MethodPost, "/v1/auth/logout", body, nil); r.status != http.StatusNoContent {
		t.Fatalf("logout status = %d", r.status)
	}
	if r := e.refreshWith(refresh); r.status != http.StatusUnauthorized {
		t.Fatalf("refresh after logout = %d", r.status)
	}
	// Logging out an unknown token is a no-op, not an error that reveals it never existed.
	if r := e.do(http.MethodPost, "/v1/auth/logout", []byte(`{"refreshToken":"nope"}`), nil); r.status != http.StatusNoContent {
		t.Fatalf("logout unknown token = %d", r.status)
	}
}

func TestSyncIsolation(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	e.createUser("bob", "password123")
	alice, _ := e.login("alice", "password123")
	bob, _ := e.login("bob", "password123")

	if r := e.put(alice, 0, backupBody("alice"), ""); r.status != http.StatusOK {
		t.Fatalf("alice put = %d %s", r.status, r.body)
	}
	if r := e.get(bob, "/v1/sync", nil); r.status != http.StatusNotFound {
		t.Fatalf("bob sees a snapshot before uploading: %d", r.status)
	}
	if r := e.put(bob, 0, backupBody("bob"), ""); r.status != http.StatusOK {
		t.Fatalf("bob put = %d %s", r.status, r.body)
	}
	if r := e.get(alice, "/v1/sync", nil); !strings.Contains(string(r.body), "alice") {
		t.Fatalf("alice got %s", r.body)
	}
	if r := e.get(bob, "/v1/sync", nil); !strings.Contains(string(r.body), "bob") {
		t.Fatalf("bob got %s", r.body)
	}
	// Revision numbers are per user; bob's revision 1 is his own, not alice's.
	if r := e.get(bob, "/v1/sync/revisions/1", nil); !strings.Contains(string(r.body), "bob") {
		t.Fatalf("bob revision 1 = %s", r.body)
	}
}

func TestSyncConflict(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")

	if r := e.put(access, 0, backupBody("one"), ""); r.status != http.StatusOK {
		t.Fatalf("first put = %d %s", r.status, r.body)
	}
	r := e.put(access, 0, backupBody("stale"), "")
	if r.status != http.StatusConflict {
		t.Fatalf("stale put = %d body %s", r.status, r.body)
	}
	var conflict conflictEnvelope
	decodeBody(t, r, &conflict)
	if conflict.Revision != 1 || conflict.Error.Code != "conflict" {
		t.Fatalf("conflict = %+v", conflict)
	}
	if r := e.put(access, 1, backupBody("two"), ""); r.status != http.StatusOK {
		t.Fatalf("second put = %d %s", r.status, r.body)
	}
	if r := e.put(access, 1, backupBody("stale-again"), ""); r.status != http.StatusConflict {
		t.Fatalf("stale second put = %d", r.status)
	}
}

func TestConcurrentPutHasOneWinner(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")
	if r := e.put(access, 0, backupBody("base"), ""); r.status != http.StatusOK {
		t.Fatalf("base put = %d", r.status)
	}

	start := make(chan struct{})
	results := make(chan int, 2)
	for i := 0; i < 2; i++ {
		go func(i int) {
			<-start
			results <- e.put(access, 1, backupBody(fmt.Sprintf("writer-%d", i)), "").status
		}(i)
	}
	close(start)
	a, b := <-results, <-results
	if !((a == http.StatusOK && b == http.StatusConflict) || (a == http.StatusConflict && b == http.StatusOK)) {
		t.Fatalf("concurrent statuses = %d, %d; want one 200 and one 409", a, b)
	}
	meta := e.meta(access)
	if meta.Revision != 2 {
		t.Fatalf("final revision = %d", meta.Revision)
	}
}

func TestPutWithoutIfMatchCannotOverwrite(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")
	if r := e.put(access, 0, backupBody("one"), ""); r.status != http.StatusOK {
		t.Fatalf("first put = %d", r.status)
	}
	if r := e.put(access, -1, backupBody("overwrite"), ""); r.status != http.StatusConflict {
		t.Fatalf("put without If-Match = %d", r.status)
	}
}

func TestPutValidatesBody(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")
	cases := []struct {
		name string
		body string
		hash string
	}{
		{"empty object", `{}`, ""},
		{"not json", `not json`, ""},
		{"zero format", `{"formatVersion":0,"schemaVersion":13}`, ""},
		{"bad hash", backupBody("x"), "abc"},
	}
	for _, tc := range cases {
		if r := e.put(access, 0, tc.body, tc.hash); r.status != http.StatusBadRequest {
			t.Fatalf("%s: status = %d body %s", tc.name, r.status, r.body)
		}
	}
	if r := e.do(http.MethodPut, "/v1/sync", nil, map[string]string{"Authorization": "Bearer " + access}); r.status != http.StatusBadRequest {
		t.Fatalf("empty body status = %d", r.status)
	}
}

func TestPutTooLarge(t *testing.T) {
	e := newTestEnv(t, func(c *Config) { c.MaxBlobBytes = 128 })
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")
	big := fmt.Sprintf(`{"formatVersion":14,"schemaVersion":13,"pad":%q}`, strings.Repeat("x", 256))
	if r := e.put(access, 0, big, ""); r.status != http.StatusRequestEntityTooLarge {
		t.Fatalf("oversized put = %d body %s", r.status, r.body)
	}
}

func (e *testEnv) meta(access string) blobMetaResponse {
	e.t.Helper()
	r := e.get(access, "/v1/sync/meta", nil)
	if r.status != http.StatusOK {
		e.t.Fatalf("meta status = %d body %s", r.status, r.body)
	}
	var m blobMetaResponse
	decodeBody(e.t, r, &m)
	return m
}

func TestSyncMetaAndETag(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")

	if m := e.meta(access); m.Revision != 0 {
		t.Fatalf("empty meta = %+v", m)
	}
	body := backupBody("one")
	if r := e.put(access, 0, body, ""); r.status != http.StatusOK {
		t.Fatalf("put = %d", r.status)
	}
	m := e.meta(access)
	if m.Revision != 1 || m.FormatVersion != 14 || m.SchemaVersion != 13 || m.Size != int64(len(body)) || len(m.ContentHash) != 64 {
		t.Fatalf("meta = %+v", m)
	}
	for _, inm := range []string{`"1"`, `W/"1"`} {
		r := e.get(access, "/v1/sync", map[string]string{"If-None-Match": inm})
		if r.status != http.StatusNotModified {
			t.Fatalf("If-None-Match %s = %d", inm, r.status)
		}
	}
	r := e.get(access, "/v1/sync", nil)
	if r.status != http.StatusOK || r.header.Get("X-Revision") != "1" || r.header.Get("ETag") != `"1"` {
		t.Fatalf("get sync status = %d headers = %v", r.status, r.header)
	}
	if string(r.body) != body {
		t.Fatalf("get sync body = %s", r.body)
	}
}

func TestContentHashHeaderIsStored(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")
	hash := strings.Repeat("ab", 32)
	if r := e.put(access, 0, backupBody("one"), hash); r.status != http.StatusOK {
		t.Fatalf("put = %d", r.status)
	}
	if m := e.meta(access); m.ContentHash != hash {
		t.Fatalf("content hash = %q", m.ContentHash)
	}
}

func TestHistoryKeepsTenRevisions(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")
	for i := int64(1); i <= 12; i++ {
		if r := e.put(access, i-1, backupBody(strconv.FormatInt(i, 10)), ""); r.status != http.StatusOK {
			t.Fatalf("put %d = %d %s", i, r.status, r.body)
		}
	}
	r := e.get(access, "/v1/sync/revisions", nil)
	if r.status != http.StatusOK {
		t.Fatalf("revisions status = %d", r.status)
	}
	var list revisionsResponse
	decodeBody(t, r, &list)
	if len(list.Revisions) != 10 {
		t.Fatalf("revisions = %d, want 10", len(list.Revisions))
	}
	if list.Revisions[0].Revision != 12 || list.Revisions[9].Revision != 3 {
		t.Fatalf("revision range = %d..%d", list.Revisions[0].Revision, list.Revisions[9].Revision)
	}
	if r := e.get(access, "/v1/sync/revisions/2", nil); r.status != http.StatusNotFound {
		t.Fatalf("pruned revision 2 = %d", r.status)
	}
	if r := e.get(access, "/v1/sync/revisions/3", nil); r.status != http.StatusOK || !strings.Contains(string(r.body), `"3"`) {
		t.Fatalf("revision 3 = %d %s", r.status, r.body)
	}
	if r := e.get(access, "/v1/sync/revisions/0", nil); r.status != http.StatusBadRequest {
		t.Fatalf("revision 0 = %d", r.status)
	}
	if r := e.get(access, "/v1/sync/revisions/nope", nil); r.status != http.StatusBadRequest {
		t.Fatalf("revision nope = %d", r.status)
	}
}

func TestDisabledUserLosesEverything(t *testing.T) {
	e := newTestEnv(t, nil)
	user := e.createUser("alice", "password123")
	access, refresh := e.login("alice", "password123")
	if err := e.store.SetDisabled(context.Background(), user.ID, true); err != nil {
		t.Fatal(err)
	}
	if r := e.get(access, "/v1/me", nil); r.status != http.StatusUnauthorized {
		t.Fatalf("me after disable = %d", r.status)
	}
	if r := e.refreshWith(refresh); r.status != http.StatusUnauthorized {
		t.Fatalf("refresh after disable = %d", r.status)
	}
	if r := e.tryLogin("alice", "password123"); r.status != http.StatusUnauthorized {
		t.Fatalf("login after disable = %d", r.status)
	}
}

func TestNoPublicRegistration(t *testing.T) {
	e := newTestEnv(t, nil)
	r := e.do(http.MethodPost, "/v1/auth/register", []byte(`{"username":"x","password":"password123"}`), nil)
	if r.status != http.StatusNotFound && r.status != http.StatusMethodNotAllowed {
		t.Fatalf("registration status = %d", r.status)
	}
}

func TestAuthIsRequired(t *testing.T) {
	e := newTestEnv(t, nil)
	for _, path := range []string{"/v1/me", "/v1/me/ai", "/v1/sync", "/v1/sync/meta", "/v1/sync/revisions"} {
		if r := e.do(http.MethodGet, path, nil, nil); r.status != http.StatusUnauthorized {
			t.Fatalf("%s without token = %d", path, r.status)
		}
	}
	if r := e.do(http.MethodGet, "/v1/me", nil, map[string]string{"Authorization": "Bearer nonsense"}); r.status != http.StatusUnauthorized {
		t.Fatalf("bad token = %d", r.status)
	}
}

func TestRefreshAndLogoutRequireARequestShape(t *testing.T) {
	e := newTestEnv(t, nil)
	if r := e.refreshWith(""); r.status != http.StatusUnauthorized {
		t.Fatalf("empty refresh = %d", r.status)
	}
	if r := e.do(http.MethodPost, "/v1/auth/refresh", []byte(`not json`), nil); r.status != http.StatusBadRequest {
		t.Fatalf("bad refresh json = %d", r.status)
	}
}

func TestIdempotentRefreshRecoversDroppedResponse(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	_, refresh1 := e.login("alice", "password123")

	body, _ := json.Marshal(refreshRequest{RefreshToken: refresh1})
	headers := map[string]string{"Content-Type": "application/json", "Idempotency-Key": "attempt-xyz"}
	r1 := e.do(http.MethodPost, "/v1/auth/refresh", body, headers)
	if r1.status != http.StatusOK {
		t.Fatalf("first refresh = %d body %s", r1.status, r1.body)
	}
	var tr1 tokenResponse
	decodeBody(t, r1, &tr1)
	// Simulate network drop: client never saw r1, retries with the exact same Idempotency-Key.
	e.clock.Advance(3 * time.Minute)
	r2 := e.do(http.MethodPost, "/v1/auth/refresh", body, headers)
	if r2.status != http.StatusOK {
		t.Fatalf("idempotent retry = %d body %s", r2.status, r2.body)
	}
	var tr tokenResponse
	decodeBody(t, r2, &tr)
	if tr.RefreshToken != tr1.RefreshToken {
		t.Fatalf("retry rotated token again: got %q, want original replacement %q", tr.RefreshToken, tr1.RefreshToken)
	}
	// Subsequent normal refresh using the newly received token succeeds.
	r3 := e.refreshWith(tr.RefreshToken)
	if r3.status != http.StatusOK {
		t.Fatalf("follow-up refresh = %d body %s", r3.status, r3.body)
	}
	var tr3 tokenResponse
	decodeBody(t, r3, &tr3)
	// Once tr.RefreshToken has been consumed, replaying refresh1 even with the old Idempotency-Key
	// must fail and revoke the family.
	if replay := e.do(http.MethodPost, "/v1/auth/refresh", body, headers); replay.status != http.StatusUnauthorized {
		t.Fatalf("replay after replacement consumed = %d, want 401", replay.status)
	}
	if afterTheft := e.refreshWith(tr3.RefreshToken); afterTheft.status != http.StatusUnauthorized {
		t.Fatalf("family token after replay theft = %d, want 401", afterTheft.status)
	}
}

func TestAccountBoundAIConfigLWWAndIsolation(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")
	e.createUser("bob", "password123")
	aliceAccess, _ := e.login("alice", "password123")
	bobAccess, _ := e.login("bob", "password123")

	// Empty initially.
	r := e.get(aliceAccess, "/v1/me/ai", nil)
	if r.status != http.StatusOK {
		t.Fatalf("initial get ai = %d body %s", r.status, r.body)
	}
	var cfg aiConfigDTO
	decodeBody(t, r, &cfg)
	if cfg.APIKey != "" || cfg.UpdatedAt != 0 {
		t.Fatalf("initial ai = %+v", cfg)
	}

	// Alice binds her API key.
	putBody, _ := json.Marshal(aiConfigDTO{
		APIKey:    "sk-alice-123",
		BaseURL:   "https://api.deepseek.com/v1",
		Model:     "deepseek-chat",
		UpdatedAt: 2000,
	})
	putResp := e.do(http.MethodPut, "/v1/me/ai", putBody, map[string]string{
		"Authorization": "Bearer " + aliceAccess,
		"Content-Type":  "application/json",
	})
	if putResp.status != http.StatusOK {
		t.Fatalf("put ai = %d body %s", putResp.status, putResp.body)
	}

	// An older device sending an outdated timestamp does not overwrite Alice's newer key.
	staleBody, _ := json.Marshal(aiConfigDTO{APIKey: "", UpdatedAt: 1000})
	staleResp := e.do(http.MethodPut, "/v1/me/ai", staleBody, map[string]string{
		"Authorization": "Bearer " + aliceAccess,
		"Content-Type":  "application/json",
	})
	decodeBody(t, staleResp, &cfg)
	if cfg.APIKey != "sk-alice-123" || cfg.UpdatedAt != 2000 {
		t.Fatalf("stale put overwrote ai = %+v", cfg)
	}

	// Bob cannot see Alice's key.
	bobResp := e.get(bobAccess, "/v1/me/ai", nil)
	decodeBody(t, bobResp, &cfg)
	if cfg.APIKey != "" {
		t.Fatalf("bob saw alice's key: %+v", cfg)
	}
}

func TestClientIPTrustsGainHeaderAndRightmostXFF(t *testing.T) {
	e := newTestEnv(t, func(c *Config) {
		c.TrustProxy = true
		c.LoginIPLimit = 2
		c.LoginUserLimit = 100
	})
	e.createUser("alice", "password123")

	// Direct unit checks on clientIP parsing and validation.
	mkReq := func(remote string, headers map[string][]string) *http.Request {
		req := httptest.NewRequest(http.MethodPost, "http://example.com/v1/auth/login", nil)
		req.RemoteAddr = remote
		for k, vals := range headers {
			for _, v := range vals {
				req.Header.Add(k, v)
			}
		}
		return req
	}

	if got := e.server.clientIP(mkReq("127.0.0.1:54321", map[string][]string{
		"X-Gain-Client-IP": {"198.51.100.7"},
		"X-Forwarded-For":  {"10.0.0.1, 203.0.113.9"},
	})); got != "198.51.100.7" {
		t.Fatalf("X-Gain-Client-IP priority: got %q, want 198.51.100.7", got)
	}
	if got := e.server.clientIP(mkReq("127.0.0.1:54321", map[string][]string{
		"X-Gain-Client-IP": {"2001:db8::1"},
	})); got != "2001:db8::1" {
		t.Fatalf("X-Gain-Client-IP IPv6: got %q, want 2001:db8::1", got)
	}
	if got := e.server.clientIP(mkReq("127.0.0.1:54321", map[string][]string{
		"X-Gain-Client-IP": {strings.Repeat(" ", 60) + "198.51.100.7"},
	})); got != "127.0.0.1" {
		t.Fatalf("oversized X-Gain-Client-IP (>64 bytes): got %q, want fallback 127.0.0.1", got)
	}
	if got := e.server.clientIP(mkReq("127.0.0.1:54321", map[string][]string{
		"X-Gain-Client-IP": {"not-an-ip"},
	})); got != "127.0.0.1" {
		t.Fatalf("invalid X-Gain-Client-IP: got %q, want fallback 127.0.0.1", got)
	}
	if got := e.server.clientIP(mkReq("127.0.0.1:54321", map[string][]string{
		"X-Forwarded-For": {"10.0.0.1, 10.0.0.2, 203.0.113.9"},
	})); got != "203.0.113.9" {
		t.Fatalf("rightmost X-Forwarded-For: got %q, want 203.0.113.9", got)
	}
	if got := e.server.clientIP(mkReq("127.0.0.1:54321", map[string][]string{
		"X-Forwarded-For": {"10.0.0.1", "203.0.113.10"},
	})); got != "203.0.113.10" {
		t.Fatalf("multi-header X-Forwarded-For: got %q, want 203.0.113.10", got)
	}
	if got := e.server.clientIP(mkReq("127.0.0.1:54321", map[string][]string{
		"X-Forwarded-For": {"203.0.113.9, invalid-rightmost"},
	})); got != "127.0.0.1" {
		t.Fatalf("invalid rightmost X-Forwarded-For must fall back to RemoteAddr: got %q", got)
	}

	untrusted := newTestEnv(t, func(c *Config) { c.TrustProxy = false })
	if got := untrusted.server.clientIP(mkReq("198.51.100.44:1234", map[string][]string{
		"X-Gain-Client-IP": {"203.0.113.1"},
		"X-Forwarded-For":  {"203.0.113.2"},
	})); got != "198.51.100.44" {
		t.Fatalf("TrustProxy=false must ignore proxy headers: got %q", got)
	}

	// End-to-end HTTP test: rotating spoofed leftmost X-Forwarded-For cannot bypass IP rate limit.
	badBody := []byte(`{"username":"alice","password":"wrong-password"}`)
	for i := 1; i <= 2; i++ {
		xff := fmt.Sprintf("198.51.100.%d, 203.0.113.50", i)
		if r := e.do(http.MethodPost, "/v1/auth/login", badBody, map[string]string{"X-Forwarded-For": xff}); r.status != http.StatusUnauthorized {
			t.Fatalf("attempt %d status = %d, want 401", i, r.status)
		}
	}
	r3 := e.do(http.MethodPost, "/v1/auth/login", badBody, map[string]string{"X-Forwarded-For": "198.51.100.99, 203.0.113.50"})
	if r3.status != http.StatusTooManyRequests {
		t.Fatalf("spoofed leftmost XFF bypassed IP rate limit: status = %d, want 429", r3.status)
	}
	// Another real client IP supplied via X-Gain-Client-IP is unaffected even if XFF mentions the limited IP.
	goodBody := []byte(`{"username":"alice","password":"password123"}`)
	rOK := e.do(http.MethodPost, "/v1/auth/login", goodBody, map[string]string{
		"X-Gain-Client-IP": "192.0.2.88",
		"X-Forwarded-For":  "203.0.113.50",
	})
	if rOK.status != http.StatusOK {
		t.Fatalf("X-Gain-Client-IP login status = %d body %s", rOK.status, rOK.body)
	}
}

func TestAuthEndpointsEnforce8KiBBodyAndValidateBeforeUserRateLimit(t *testing.T) {
	e := newTestEnv(t, func(c *Config) {
		c.LoginIPLimit = 100
		c.LoginUserLimit = 5
	})
	e.createUser("alice", "password123")
	access, _ := e.login("alice", "password123")

	// Clear the userLimiter entry from setup login so we start at 0 entries.
	e.server.userLimiter.mu.Lock()
	clear(e.server.userLimiter.entries)
	e.server.userLimiter.mu.Unlock()

	bigVal := strings.Repeat("x", 9<<10)
	pad := strings.Repeat(" ", 9<<10) // > 8 KiB, < 1 MiB
	for _, tc := range []struct {
		name    string
		path    string
		body    string
		headers map[string]string
	}{
		{"login large field", "/v1/auth/login", fmt.Sprintf(`{"username":"alice","password":%q}`, bigVal), nil},
		{"login trailing pad", "/v1/auth/login", `{"username":"alice","password":"password123"}` + pad, nil},
		{"refresh large field", "/v1/auth/refresh", fmt.Sprintf(`{"refreshToken":%q}`, bigVal), nil},
		{"logout large field", "/v1/auth/logout", fmt.Sprintf(`{"refreshToken":%q}`, bigVal), nil},
		{"password large field", "/v1/auth/password", fmt.Sprintf(`{"oldPassword":"password123","newPassword":%q}`, bigVal), map[string]string{"Authorization": "Bearer " + access}},
	} {
		r := e.do(http.MethodPost, tc.path, []byte(tc.body), tc.headers)
		if r.status != http.StatusRequestEntityTooLarge {
			t.Fatalf("%s (%s) with >8KiB body: status = %d body %s, want 413", tc.name, tc.path, r.status, r.body)
		}
	}

	// Malformed usernames or invalid-length passwords must never allocate entries in userLimiter.
	for _, bad := range []loginRequest{
		{Username: "ab", Password: "password123"},
		{Username: "invalid user!", Password: "password123"},
		{Username: strings.Repeat("u", 200), Password: "password123"},
		{Username: "alice", Password: "short"},
		{Username: "alice", Password: strings.Repeat("p", 300)},
	} {
		b, _ := json.Marshal(bad)
		r := e.do(http.MethodPost, "/v1/auth/login", b, map[string]string{"Content-Type": "application/json"})
		if r.status != http.StatusUnauthorized {
			t.Fatalf("bad login %q status = %d, want 401", bad.Username, r.status)
		}
	}
	e.server.userLimiter.mu.Lock()
	gotEntries := len(e.server.userLimiter.entries)
	e.server.userLimiter.mu.Unlock()
	if gotEntries != 0 {
		t.Fatalf("userLimiter stored %d invalid-credential entries, want 0", gotEntries)
	}
}

func TestRateLimiterBoundsMemoryAndEvictsExpiredThenOldest(t *testing.T) {
	window := 5 * time.Minute
	l := newRateLimiter(2, window)
	t0 := time.Date(2026, 10, 27, 12, 0, 0, 0, time.UTC)

	// 1. Insert one earliest entry at t0, then fill up to 10,000 active entries at t0+1m.
	if ok, _ := l.allow("ip:oldest", t0); !ok {
		t.Fatal("allow ip:oldest failed")
	}
	for i := 1; i < 10_000; i++ {
		if ok, _ := l.allow(fmt.Sprintf("ip:%d", i), t0.Add(time.Minute)); !ok {
			t.Fatalf("allow ip:%d failed", i)
		}
	}
	// Adding one more active entry when full must evict the earliest entry ("ip:oldest") and cap len at 10,000.
	if ok, _ := l.allow("ip:overflow", t0.Add(2*time.Minute)); !ok {
		t.Fatal("allow ip:overflow failed")
	}
	l.mu.Lock()
	n := len(l.entries)
	_, oldestStillThere := l.entries["ip:oldest"]
	_, newerStillThere := l.entries["ip:1"]
	l.mu.Unlock()
	if n > 10_000 {
		t.Fatalf("rateLimiter entries grew to %d, want <= 10000", n)
	}
	if oldestStillThere {
		t.Fatal("expected earliest entry ip:oldest to be evicted when full")
	}
	if !newerStillThere {
		t.Fatal("expected newer entry ip:1 to remain")
	}

	// 2. When full and expired entries exist (even if now - lastSweep < window), expired entries are swept first
	// without evicting unexpired active entries.
	l2 := newRateLimiter(2, window)
	l2.allow("ip:init", t0) // sets lastSweep = t0
	l2.allow("ip:expiring", t0.Add(2*time.Minute))
	l2.allow("ip:keeper", t0.Add(5*time.Minute)) // triggers periodic sweep at t0+5m (ip:init removed; ip:expiring age=3m kept)
	for i := 0; i < 9_998; i++ {
		l2.allow(fmt.Sprintf("ip:fill:%d", i), t0.Add(6*time.Minute))
	}
	// At t0+7m30s: now - lastSweep = 2m30s < 5m, ip:expiring is expired (5m30s >= 5m), ip:keeper is active (2m30s < 5m).
	l2.allow("ip:new", t0.Add(7*time.Minute+30*time.Second))
	l2.mu.Lock()
	_, expiringExists := l2.entries["ip:expiring"]
	_, keeperExists := l2.entries["ip:keeper"]
	n2 := len(l2.entries)
	l2.mu.Unlock()
	if expiringExists {
		t.Fatal("expected expired entry ip:expiring to be swept at capacity")
	}
	if !keeperExists {
		t.Fatal("expected active entry ip:keeper not to be evicted when expired entries could be swept")
	}
	if n2 > 10_000 {
		t.Fatalf("l2 entries = %d, want <= 10000", n2)
	}

	// 3. Injected small capacity (maxEntries=3) via newRateLimiterWithMax and Config.RateLimitMaxEntries,
	// including verification that a rate-limited key at capacity cannot evict itself.
	small := newRateLimiterWithMax(1, window, 3)
	small.allow("ip:a", t0)
	small.allow("ip:b", t0.Add(time.Second))
	small.allow("ip:c", t0.Add(2*time.Second))
	if ok, _ := small.allow("ip:a", t0.Add(3*time.Second)); ok {
		t.Fatal("rate-limited key ip:a evicted itself at full capacity")
	}
	small.allow("ip:d", t0.Add(4*time.Second)) // evicts ip:a (earliest start = t0)
	small.mu.Lock()
	_, aExists := small.entries["ip:a"]
	_, bExists := small.entries["ip:b"]
	smallLen := len(small.entries)
	small.mu.Unlock()
	if smallLen != 3 || aExists || !bExists {
		t.Fatalf("small cap state: len=%d aExists=%v bExists=%v", smallLen, aExists, bExists)
	}

	eSmall := newTestEnv(t, func(c *Config) {
		c.TrustProxy = true
		c.RateLimitMaxEntries = 4
	})
	for i := 0; i < 10; i++ {
		eSmall.do(http.MethodPost, "/v1/auth/login", []byte(`{"username":"alice","password":"wrong-password"}`), map[string]string{
			"X-Gain-Client-IP": fmt.Sprintf("198.51.100.%d", i+1),
		})
	}
	eSmall.server.ipLimiter.mu.Lock()
	ipLen := len(eSmall.server.ipLimiter.entries)
	eSmall.server.ipLimiter.mu.Unlock()
	if ipLen > 4 {
		t.Fatalf("Config.RateLimitMaxEntries=4 exceeded: got %d", ipLen)
	}
}

func TestDefaultMaxBlobBytesIs64MiB(t *testing.T) {
	e := newTestEnv(t, nil)
	srv, err := New(Config{Store: e.store, Hasher: e.hasher})
	if err != nil {
		t.Fatal(err)
	}
	if srv.maxBlob != 64<<20 {
		t.Fatalf("default maxBlob = %d, want %d (64 MiB)", srv.maxBlob, 64<<20)
	}
}

func TestIdempotentRefreshOutOfOrderAndConcurrentRetries(t *testing.T) {
	e := newTestEnv(t, nil)
	e.createUser("alice", "password123")

	// Part 1: Out-of-order responses for the same Idempotency-Key.
	// Client sends attempt 1, times out locally, sends retry 2 with the same Idempotency-Key,
	// but ends up receiving/persisting response 1's token. Using response 1's token later must
	// NOT trigger family revocation.
	_, refresh1 := e.login("alice", "password123")
	body1, _ := json.Marshal(refreshRequest{RefreshToken: refresh1})
	headers1 := map[string]string{"Content-Type": "application/json", "Idempotency-Key": "attempt-ooo"}

	r1 := e.do(http.MethodPost, "/v1/auth/refresh", body1, headers1)
	if r1.status != http.StatusOK {
		t.Fatalf("first refresh = %d body %s", r1.status, r1.body)
	}
	var tr1 tokenResponse
	decodeBody(t, r1, &tr1)

	e.clock.Advance(10 * time.Second)
	r2 := e.do(http.MethodPost, "/v1/auth/refresh", body1, headers1)
	if r2.status != http.StatusOK {
		t.Fatalf("retry refresh = %d body %s", r2.status, r2.body)
	}
	var tr2 tokenResponse
	decodeBody(t, r2, &tr2)

	// Both access tokens issued across the retry must be valid.
	if me1 := e.get(tr1.AccessToken, "/v1/me", nil); me1.status != http.StatusOK {
		t.Fatalf("tr1 access token status = %d", me1.status)
	}
	if me2 := e.get(tr2.AccessToken, "/v1/me", nil); me2.status != http.StatusOK {
		t.Fatalf("tr2 access token status = %d", me2.status)
	}

	// Client persisted tr1.RefreshToken (out-of-order response 1) and rotates it in the next cycle.
	e.clock.Advance(20 * time.Minute)
	nextBody, _ := json.Marshal(refreshRequest{RefreshToken: tr1.RefreshToken})
	r3 := e.do(http.MethodPost, "/v1/auth/refresh", nextBody, map[string]string{
		"Content-Type":    "application/json",
		"Idempotency-Key": "attempt-next",
	})
	if r3.status != http.StatusOK {
		t.Fatalf("follow-up refresh with first response token failed (falsely revoked family): status = %d body %s", r3.status, r3.body)
	}

	// Part 2: Concurrent duplicate refresh requests sharing the same Idempotency-Key.
	_, refreshConc := e.login("alice", "password123")
	concBody, _ := json.Marshal(refreshRequest{RefreshToken: refreshConc})
	const workers = 6
	start := make(chan struct{})
	resps := make([]response, workers)
	var wg sync.WaitGroup
	for i := 0; i < workers; i++ {
		wg.Add(1)
		go func(idx int) {
			defer wg.Done()
			<-start
			resps[idx] = e.do(http.MethodPost, "/v1/auth/refresh", concBody, map[string]string{
				"Content-Type":    "application/json",
				"Idempotency-Key": "attempt-concurrent",
			})
		}(i)
	}
	close(start)
	wg.Wait()

	var tokens []tokenResponse
	for i, resp := range resps {
		if resp.status != http.StatusOK {
			t.Fatalf("concurrent refresh[%d] = %d body %s", i, resp.status, resp.body)
		}
		var tr tokenResponse
		decodeBody(t, resp, &tr)
		tokens = append(tokens, tr)
	}
	for i := 1; i < len(tokens); i++ {
		if tokens[i].RefreshToken != tokens[0].RefreshToken {
			t.Fatalf("concurrent idempotent refresh minted divergent tokens: [0]=%q [%d]=%q", tokens[0].RefreshToken, i, tokens[i].RefreshToken)
		}
	}
	// Rotating the converged token afterwards succeeds cleanly.
	if follow := e.refreshWith(tokens[0].RefreshToken); follow.status != http.StatusOK {
		t.Fatalf("follow-up after concurrent refresh = %d body %s", follow.status, follow.body)
	}
}
