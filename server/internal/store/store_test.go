package store

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"path/filepath"
	"sync"
	"testing"
	"time"
)

func testStore(t *testing.T) *Store {
	t.Helper()
	s, err := Open(filepath.Join(t.TempDir(), "test.db"), Options{History: 3})
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { s.Close() })
	return s
}

func TestCreateUserRejectsDuplicateUsernameCaseInsensitively(t *testing.T) {
	s := testStore(t)
	ctx := context.Background()
	now := time.Now()
	if _, err := s.CreateUser(ctx, "Alice", "hash", now); err != nil {
		t.Fatal(err)
	}
	if _, err := s.CreateUser(ctx, "alice", "hash", now); !errors.Is(err, ErrDuplicateUsername) {
		t.Fatalf("second create = %v, want ErrDuplicateUsername", err)
	}
}

func TestExpiredRefreshTokenCannotRotate(t *testing.T) {
	s := testStore(t)
	ctx := context.Background()
	now := time.Now().UTC()
	user, err := s.CreateUser(ctx, "alice", "hash", now)
	if err != nil {
		t.Fatal(err)
	}
	if err := s.CreateRefreshToken(ctx, user.ID, "family", []byte("old"), now.Add(-time.Minute), now.Add(-time.Hour)); err != nil {
		t.Fatal(err)
	}
	if _, err := s.RotateRefresh(ctx, []byte("old"), []byte("new"), now.Add(time.Hour), now); !errors.Is(err, ErrNotFound) {
		t.Fatalf("rotate expired = %v, want ErrNotFound", err)
	}
}

func TestPurgeExpiredRemovesOldTokens(t *testing.T) {
	s := testStore(t)
	ctx := context.Background()
	now := time.Now().UTC()
	user, err := s.CreateUser(ctx, "alice", "hash", now)
	if err != nil {
		t.Fatal(err)
	}
	if err := s.CreateAccessToken(ctx, user.ID, []byte("a"), now.Add(-time.Minute), now.Add(-time.Hour)); err != nil {
		t.Fatal(err)
	}
	if err := s.CreateRefreshToken(ctx, user.ID, "f1", []byte("r1"), now.Add(-time.Minute), now.Add(-time.Hour)); err != nil {
		t.Fatal(err)
	}
	if err := s.CreateRefreshToken(ctx, user.ID, "f2", []byte("r2"), now.Add(time.Hour), now.Add(-time.Hour)); err != nil {
		t.Fatal(err)
	}
	if err := s.PurgeExpired(ctx, now); err != nil {
		t.Fatal(err)
	}
	var access, refresh int
	if err := s.db.QueryRow(`SELECT COUNT(*) FROM access_tokens`).Scan(&access); err != nil {
		t.Fatal(err)
	}
	if err := s.db.QueryRow(`SELECT COUNT(*) FROM refresh_tokens`).Scan(&refresh); err != nil {
		t.Fatal(err)
	}
	if access != 0 || refresh != 1 {
		t.Fatalf("after purge: access=%d refresh=%d, want 0 and 1", access, refresh)
	}
}

func TestPutBlobRevisionAndHistory(t *testing.T) {
	s := testStore(t)
	ctx := context.Background()
	now := time.Now().UTC()
	user, err := s.CreateUser(ctx, "alice", "hash", now)
	if err != nil {
		t.Fatal(err)
	}
	blob := func(hash string) Blob {
		return Blob{BlobMeta: BlobMeta{ContentHash: hash, FormatVersion: 14, SchemaVersion: 13}, Data: []byte(hash)}
	}
	if rev, err := s.PutBlob(ctx, user.ID, 0, blob("a"), now); err != nil || rev != 1 {
		t.Fatalf("put a = %d, %v", rev, err)
	}
	if _, err := s.PutBlob(ctx, user.ID, 0, blob("stale"), now); !errors.Is(err, ErrConflict) {
		t.Fatalf("stale put = %v", err)
	}
	if rev, err := s.PutBlob(ctx, user.ID, 1, blob("b"), now.Add(time.Hour)); err != nil || rev != 2 {
		t.Fatalf("put b = %d, %v", rev, err)
	}
	if rev, err := s.PutBlob(ctx, user.ID, 2, blob("c"), now.Add(2*time.Hour)); err != nil || rev != 3 {
		t.Fatalf("put c = %d, %v", rev, err)
	}
	// History is 3 in this test: current 3 plus revisions 1 and 2.
	if first, err := s.GetRevision(ctx, user.ID, 1); err != nil || first.UpdatedAt.Unix() != now.Unix() {
		t.Fatalf("revision 1 must keep its original save time: got %v, %v", first.UpdatedAt, err)
	}
	if _, err := s.GetRevision(ctx, user.ID, 2); err != nil {
		t.Fatalf("revision 2 missing: %v", err)
	}
	if rev, err := s.PutBlob(ctx, user.ID, 3, blob("d"), now.Add(3*time.Hour)); err != nil || rev != 4 {
		t.Fatalf("put d = %d, %v", rev, err)
	}
	if _, err := s.GetRevision(ctx, user.ID, 1); !errors.Is(err, ErrNotFound) {
		t.Fatalf("revision 1 survived pruning: %v", err)
	}
	if _, err := s.GetRevision(ctx, user.ID, 2); err != nil {
		t.Fatalf("revision 2 should still exist: %v", err)
	}
}

func TestUsersAreIsolatedAtTheStoreLayer(t *testing.T) {
	s := testStore(t)
	ctx := context.Background()
	now := time.Now().UTC()
	a, _ := s.CreateUser(ctx, "alice", "hash", now)
	b, _ := s.CreateUser(ctx, "bob", "hash", now)
	if _, err := s.PutBlob(ctx, a.ID, 0, Blob{BlobMeta: BlobMeta{ContentHash: "a", FormatVersion: 14, SchemaVersion: 13}, Data: []byte("alice")}, now); err != nil {
		t.Fatal(err)
	}
	if _, err := s.GetBlob(ctx, b.ID); !errors.Is(err, ErrNotFound) {
		t.Fatalf("bob can read a blob: %v", err)
	}
	if rev, err := s.PutBlob(ctx, b.ID, 0, Blob{BlobMeta: BlobMeta{ContentHash: "b", FormatVersion: 14, SchemaVersion: 13}, Data: []byte("bob")}, now); err != nil || rev != 1 {
		t.Fatalf("bob first put = %d, %v", rev, err)
	}
}
func TestListRevisionsReturnsNewestFirst(t *testing.T) {
	s := testStore(t)
	ctx := context.Background()
	now := time.Now().UTC()
	user, _ := s.CreateUser(ctx, "alice", "hash", now)
	blob := func(hash string) Blob {
		return Blob{BlobMeta: BlobMeta{ContentHash: hash, FormatVersion: 14, SchemaVersion: 13}, Data: []byte(hash)}
	}
	for i := int64(1); i <= 5; i++ {
		if _, err := s.PutBlob(ctx, user.ID, i-1, blob("x"), now); err != nil {
			t.Fatal(err)
		}
	}
	list, err := s.ListRevisions(ctx, user.ID, 50)
	if err != nil {
		t.Fatalf("ListRevisions: %v", err)
	}
	if len(list) != 3 {
		t.Fatalf("len = %d, want 3 (history option)", len(list))
	}
	if list[0].Revision != 5 || list[len(list)-1].Revision != 3 {
		t.Fatalf("revisions = %d..%d", list[0].Revision, list[len(list)-1].Revision)
	}
}

func TestBackupToProducesAReadableCopy(t *testing.T) {
	s := testStore(t)
	ctx := context.Background()
	now := time.Now().UTC()
	if _, err := s.CreateUser(ctx, "alice", "hash", now); err != nil {
		t.Fatal(err)
	}
	out := filepath.Join(t.TempDir(), "copy.db")
	if err := s.BackupTo(ctx, out); err != nil {
		t.Fatalf("BackupTo: %v", err)
	}
	copy, err := Open(out, Options{History: 3})
	if err != nil {
		t.Fatalf("open copy: %v", err)
	}
	defer copy.Close()
	if _, err := copy.UserByUsername(ctx, "alice"); err != nil {
		t.Fatalf("user missing from copy: %v", err)
	}
	if err := s.BackupTo(ctx, out); err == nil {
		t.Fatal("BackupTo overwrote an existing file")
	}
}

func TestMigrateFromV1ToV2AndIdempotentRefresh(t *testing.T) {
	ctx := context.Background()
	dbPath := filepath.Join(t.TempDir(), "v1.db")
	// Build a true schema v1 database without attempt_id or user_ai_configs.
	s, err := Open(dbPath, Options{History: 3})
	if err != nil {
		t.Fatal(err)
	}
	now := time.Now().UTC()
	u, err := s.CreateUser(ctx, "alice", "hash", now)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := s.db.ExecContext(ctx, `DROP TABLE user_ai_configs; CREATE TABLE refresh_v1 (
		token_hash BLOB PRIMARY KEY, user_id TEXT NOT NULL, family_id TEXT NOT NULL,
		expires_at INTEGER NOT NULL, created_at INTEGER NOT NULL, revoked_at INTEGER, replaced_by BLOB
	); DROP TABLE refresh_tokens; ALTER TABLE refresh_v1 RENAME TO refresh_tokens; PRAGMA user_version = 1`); err != nil {
		t.Fatal(err)
	}
	_ = s.Close()

	migrated, err := Open(dbPath, Options{History: 3})
	if err != nil {
		t.Fatalf("open v1 db for migration: %v", err)
	}
	defer migrated.Close()

	if err := migrated.CreateRefreshToken(ctx, u.ID, "fam", []byte("r1"), now.Add(time.Hour), now); err != nil {
		t.Fatal(err)
	}
	// First refresh drops on network after server commits r1 -> r2 under attempt "att-1".
	if _, err := migrated.RotateRefresh(ctx, []byte("r1"), []byte("r2"), now.Add(time.Hour), now, "att-1"); err != nil {
		t.Fatalf("first rotate: %v", err)
	}
	// Retrying r1 with the SAME attempt "att-1" while r2 is unused advances cleanly to r3.
	if _, err := migrated.RotateRefresh(ctx, []byte("r1"), []byte("r3"), now.Add(time.Hour), now.Add(5*time.Minute), "att-1"); err != nil {
		t.Fatalf("idempotent retry rotate: %v", err)
	}
	// An attacker replaying r1 with a DIFFERENT attempt revokes the family.
	if _, err := migrated.RotateRefresh(ctx, []byte("r1"), []byte("r4"), now.Add(time.Hour), now.Add(6*time.Minute), "attacker"); !errors.Is(err, ErrTokenReused) {
		t.Fatalf("attacker replay = %v, want ErrTokenReused", err)
	}
	// Now r3 is also revoked because its family was revoked.
	if _, err := migrated.RotateRefresh(ctx, []byte("r3"), []byte("r5"), now.Add(time.Hour), now.Add(7*time.Minute), "att-2"); !errors.Is(err, ErrTokenReused) {
		t.Fatalf("family after theft = %v, want ErrTokenReused", err)
	}
}

func TestStoreOutOfOrderIdempotentRefreshDoesNotRevokeFamily(t *testing.T) {
	s := testStore(t)
	ctx := context.Background()
	now := time.Now().UTC()
	u, err := s.CreateUser(ctx, "alice", "hash", now)
	if err != nil {
		t.Fatal(err)
	}
	if err := s.CreateRefreshToken(ctx, u.ID, "fam", []byte("r1"), now.Add(time.Hour), now); err != nil {
		t.Fatal(err)
	}
	// Attempt 1 commits r1 -> r2 under "att-1".
	if _, err := s.RotateRefresh(ctx, []byte("r1"), []byte("r2"), now.Add(time.Hour), now, "att-1"); err != nil {
		t.Fatalf("first rotate: %v", err)
	}
	// Retry of "att-1" commits r2 -> r3 while r2 was never consumed by the client.
	if _, err := s.RotateRefresh(ctx, []byte("r1"), []byte("r3"), now.Add(time.Hour), now.Add(10*time.Second), "att-1"); err != nil {
		t.Fatalf("retry rotate: %v", err)
	}
	// Out-of-order response 1 reached the client, so the client later rotates r2 with "att-2".
	if _, err := s.RotateRefresh(ctx, []byte("r2"), []byte("r4"), now.Add(time.Hour), now.Add(20*time.Minute), "att-2"); err != nil {
		t.Fatalf("out-of-order r2 rotation falsely failed: %v", err)
	}
	// Once r4 has been issued, neither r2 nor r3 can be used again with another attempt.
	if _, err := s.RotateRefresh(ctx, []byte("r4"), []byte("r5"), now.Add(time.Hour), now.Add(30*time.Minute), "att-3"); err != nil {
		t.Fatalf("follow-up r4 rotation: %v", err)
	}
	if _, err := s.RotateRefresh(ctx, []byte("r3"), []byte("r6"), now.Add(time.Hour), now.Add(31*time.Minute), "attacker"); !errors.Is(err, ErrTokenReused) {
		t.Fatalf("stale sibling r3 reuse = %v, want ErrTokenReused", err)
	}
	if _, err := s.RotateRefresh(ctx, []byte("r5"), []byte("r7"), now.Add(time.Hour), now.Add(32*time.Minute), "att-4"); !errors.Is(err, ErrTokenReused) {
		t.Fatalf("family after r3 replay = %v, want ErrTokenReused", err)
	}
}

func TestReadQueriesDoNotBlockDuringWriteLockContention(t *testing.T) {
	ctx := context.Background()
	dbPath := filepath.Join(t.TempDir(), "wal-pool.db")
	s, err := Open(dbPath, Options{History: 3})
	if err != nil {
		t.Fatal(err)
	}
	defer s.Close()

	now := time.Now().UTC()
	user, err := s.CreateUser(ctx, "alice", "hash", now)
	if err != nil {
		t.Fatal(err)
	}
	tokHash := []byte("access-token-hash-0123456789abcd")
	if err := s.CreateAccessToken(ctx, user.ID, tokHash, now.Add(time.Hour), now); err != nil {
		t.Fatal(err)
	}
	for i := int64(1); i <= 2; i++ {
		b := Blob{
			BlobMeta: BlobMeta{ContentHash: fmt.Sprintf("h%d", i), FormatVersion: 20, SchemaVersion: 18},
			Data:     []byte(fmt.Sprintf(`{"rev":%d}`, i)),
		}
		if _, err := s.PutBlob(ctx, user.ID, i-1, b, now); err != nil {
			t.Fatal(err)
		}
	}
	if _, err := s.PutAIConfig(ctx, user.ID, AIConfig{APIKey: "sk-test", BaseURL: "https://example.com", Model: "m", UpdatedAt: 100}); err != nil {
		t.Fatal(err)
	}

	// Verify readDB strictly enforces query_only(1) and separate pool caps.
	if _, err := s.readDB.ExecContext(ctx, `DELETE FROM users`); err == nil {
		t.Fatal("readDB permitted a write statement; query_only(1) not active")
	}

	// Acquire the SQLite write lock externally (simulating a long PutBlob or VACUUM INTO flush)
	// and queue 4 concurrent writers against Store so every write pool slot is saturated.
	blocker, err := sql.Open("sqlite", "file:"+dbPath+"?_pragma=busy_timeout(10000)&_txlock=immediate")
	if err != nil {
		t.Fatal(err)
	}
	defer blocker.Close()

	holdTx, err := blocker.BeginTx(ctx, nil)
	if err != nil {
		t.Fatal(err)
	}
	defer holdTx.Rollback()
	if _, err := holdTx.ExecContext(ctx, `UPDATE user_ai_configs SET model = 'holding-lock' WHERE user_id = ?`, user.ID); err != nil {
		t.Fatal(err)
	}

	var writers sync.WaitGroup
	writerErrs := make(chan error, 4)
	for i := 0; i < 4; i++ {
		writers.Add(1)
		go func(idx int) {
			defer writers.Done()
			_, wErr := s.PutAIConfig(ctx, user.ID, AIConfig{
				APIKey:    "sk-test",
				BaseURL:   "https://example.com",
				Model:     fmt.Sprintf("queued-%d", idx),
				UpdatedAt: int64(200 + idx),
			})
			writerErrs <- wErr
		}(i)
	}
	// Give the 4 writers a brief moment to enter BeginTx and saturate the write pool.
	time.Sleep(40 * time.Millisecond)

	// Every read endpoint must still respond promptly via readDB while writeDB is locked & saturated.
	readCtx, cancel := context.WithTimeout(ctx, 200*time.Millisecond)
	defer cancel()

	if err := s.Ping(readCtx); err != nil {
		t.Fatalf("Ping blocked during write lock: %v", err)
	}
	if u, err := s.UserByAccessToken(readCtx, tokHash, now); err != nil || u.ID != user.ID {
		t.Fatalf("UserByAccessToken blocked or failed: %v, %+v", err, u)
	}
	if m, err := s.Meta(readCtx, user.ID); err != nil || m.Revision != 2 {
		t.Fatalf("Meta blocked or failed: %v, %+v", err, m)
	}
	if b, err := s.GetBlob(readCtx, user.ID); err != nil || b.Revision != 2 {
		t.Fatalf("GetBlob blocked or failed: %v, %+v", err, b)
	}
	if b1, err := s.GetRevision(readCtx, user.ID, 1); err != nil || b1.Revision != 1 {
		t.Fatalf("GetRevision blocked or failed: %v, %+v", err, b1)
	}
	if revs, err := s.ListRevisions(readCtx, user.ID, 10); err != nil || len(revs) != 2 {
		t.Fatalf("ListRevisions blocked or failed: %v, %+v", err, revs)
	}
	if ai, err := s.GetAIConfig(readCtx, user.ID); err != nil || ai.APIKey != "sk-test" {
		t.Fatalf("GetAIConfig blocked or failed: %v, %+v", err, ai)
	}

	_ = holdTx.Rollback()
	writers.Wait()
	close(writerErrs)
	for wErr := range writerErrs {
		if wErr != nil {
			t.Fatalf("queued writer failed after lock release: %v", wErr)
		}
	}
}

func TestOpenMemoryDatabaseWorksAcrossReadsAndWrites(t *testing.T) {
	s, err := Open(":memory:", Options{History: 3})
	if err != nil {
		t.Fatal(err)
	}
	defer s.Close()

	ctx := context.Background()
	now := time.Now().UTC()
	user, err := s.CreateUser(ctx, "alice", "hash", now)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := s.PutBlob(ctx, user.ID, 0, Blob{
		BlobMeta: BlobMeta{ContentHash: "h1", FormatVersion: 20, SchemaVersion: 18},
		Data:     []byte(`{"ok":true}`),
	}, now); err != nil {
		t.Fatal(err)
	}

	var wg sync.WaitGroup
	errs := make(chan error, 8)
	for i := 0; i < 8; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			b, rErr := s.GetBlob(ctx, user.ID)
			if rErr != nil {
				errs <- rErr
				return
			}
			if b.Revision != 1 {
				errs <- fmt.Errorf("revision = %d, want 1", b.Revision)
			}
		}()
	}
	wg.Wait()
	close(errs)
	for rErr := range errs {
		t.Fatalf("concurrent :memory: read failed: %v", rErr)
	}
}
