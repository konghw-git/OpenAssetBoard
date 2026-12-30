package main

import "testing"

func TestDefaultMaxBlobBytesMatchesClient64MiB(t *testing.T) {
	if defaultMaxBlobBytes != 64<<20 {
		t.Fatalf("defaultMaxBlobBytes = %d, want %d (64 MiB)", defaultMaxBlobBytes, 64<<20)
	}
}
